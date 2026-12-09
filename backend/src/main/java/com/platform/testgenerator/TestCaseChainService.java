package com.platform.testgenerator;

import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jayway.jsonpath.JsonPath;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class TestCaseChainService {
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    private static final Set<String> BINDABLE_FIELDS = Set.of("headers", "pathParams", "queryParams", "body");
    private static final Pattern VARIABLE = Pattern.compile("\\{\\{([^{}]+)}}");
    // Definite property and array selectors. Quoted properties may include punctuation and spaces.
    private static final String DEFINITE_JSON_PATH = "\\$(?:\\.[^\\s.*\\[\\]()]+|\\[(?:[0-9]+|"
            + "'(?:[^'\\\\]|\\\\.)*'|\"(?:[^\"\\\\]|\\\\.)*\")\\])*";

    private final TestCaseRepository cases;

    public TestCaseChainService(TestCaseRepository cases) {
        this.cases = cases;
    }

    @Transactional
    public List<TestCaseDto> configure(List<Step> steps, int firstOrderIndex) {
        if (steps == null || steps.size() < 2) {
            throw new IllegalArgumentException("A test chain requires at least two steps");
        }
        List<TestCaseEntity> testCases = loadCases(steps);
        Set<String> previousVariables = new HashSet<>();
        for (TestCaseEntity testCase : testCases) {
            testCase.extractions().forEach(rule -> previousVariables.add(rule.path("variableName").asText()));
        }
        Set<String> available = new HashSet<>();
        List<PreparedStep> prepared = new ArrayList<>(steps.size());
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            TestCaseEntity testCase = testCases.get(i);
            JsonNode originalRequest = testCase.requestBeforeChaining();
            JsonNode request = originalRequest.deepCopy();
            var boundPaths = step.bindings().keySet().stream().sorted().map(JsonPointer::compile).toList();
            Set<JsonPointer> applied = new HashSet<>();
            for (JsonPointer path : boundPaths) {
                ensureDisjoint(path, applied);
                String variable = step.bindings().get(path.toString());
                if (!available.contains(variable)) {
                    throw new IllegalArgumentException("No earlier step extracts variable: " + variable);
                }
                bind(request, path, variable);
                applied.add(path);
            }
            // Older chains may already have replaced request values before originals were persisted.
            // Reject updates that would orphan those existing references.
            if (containsRemovedVariable(originalRequest, previousVariables, available)) {
                throw new IllegalArgumentException("Cannot restore an original request value for a previous chain binding");
            }

            var extractions = NODES.arrayNode();
            Set<String> stepVariables = new HashSet<>();
            for (Extraction extraction : step.extractions()) {
                if (!stepVariables.add(extraction.variableName())) {
                    throw new IllegalArgumentException("Duplicate extraction variable: " + extraction.variableName());
                }
                extractions.add(extraction.toJson());
            }
            available.addAll(stepVariables);
            prepared.add(new PreparedStep(testCase, Math.addExact(firstOrderIndex, i), request, extractions,
                    boundPaths.isEmpty() ? null : originalRequest));
        }
        for (PreparedStep step : prepared) {
            step.testCase().configureStep(step.orderIndex(), step.request(), step.extractions(), step.originalRequest());
        }
        return prepared.stream().map(step -> step.testCase().toDto()).toList();
    }

    private List<TestCaseEntity> loadCases(List<Step> steps) {
        List<TestCaseEntity> testCases = new ArrayList<>(steps.size());
        Set<UUID> usedIds = new HashSet<>();
        for (Step step : steps) {
            if (!usedIds.add(step.testCaseId())) {
                throw new IllegalArgumentException("A test case may appear only once in a chain");
            }
            TestCaseEntity testCase = cases.findById(step.testCaseId())
                    .orElseThrow(() -> new IllegalArgumentException("Unknown test case: " + step.testCaseId()));
            if (!testCases.isEmpty()) {
                TestCaseEntity first = testCases.getFirst();
                boolean conflictingSuites = first.suiteId() != null && testCase.suiteId() != null
                        && !Objects.equals(first.suiteId(), testCase.suiteId());
                if (conflictingSuites || !Objects.equals(first.projectId(), testCase.projectId())) {
                    throw new IllegalArgumentException("Chain steps must belong to the same project and suite");
                }
            }
            testCases.add(testCase);
        }
        return testCases;
    }

    private boolean containsRemovedVariable(JsonNode node, Set<String> previousVariables, Set<String> available) {
        if (node.isTextual()) {
            return VARIABLE.matcher(node.textValue()).results().map(match -> match.group(1))
                    .anyMatch(variable -> previousVariables.contains(variable) && !available.contains(variable));
        }
        for (JsonNode child : node) {
            if (containsRemovedVariable(child, previousVariables, available)) {
                return true;
            }
        }
        return false;
    }

    private void ensureDisjoint(JsonPointer path, Set<JsonPointer> applied) {
        for (JsonPointer parent = path; parent != null; parent = parent.head()) {
            if (applied.contains(parent)) {
                throw new IllegalArgumentException("Chain bindings must target distinct, non-overlapping request fields");
            }
        }
    }

    private void bind(JsonNode request, JsonPointer path, String variable) {
        String rootField = path.getMatchingProperty();
        if (rootField == null || !BINDABLE_FIELDS.contains(rootField) || request.at(path).isMissingNode()
                || (!"body".equals(rootField) && path.tail().matches())) {
            throw new IllegalArgumentException("Chain binding must select an existing request value: " + path);
        }
        JsonNode value = NODES.textNode("{{" + variable + "}}");
        JsonNode parent = request.at(path.head());
        if (parent instanceof ObjectNode object) {
            object.set(path.last().getMatchingProperty(), value);
        } else if (parent instanceof ArrayNode array) {
            array.set(path.last().getMatchingIndex(), value);
        }
    }

    public record Step(UUID testCaseId, List<Extraction> extractions, Map<String, String> bindings) {
        public Step {
            Objects.requireNonNull(testCaseId, "testCaseId");
            extractions = List.copyOf(extractions);
            bindings = Map.copyOf(bindings);
        }
    }

    public record Extraction(String variableName, String source, String jsonPath, String headerName) {
        public Extraction {
            if (variableName == null || variableName.isBlank() || variableName.matches(".*[{}].*")) {
                throw new IllegalArgumentException("Extraction requires a variable name usable in a template");
            }
            if ("BODY".equals(source)) {
                if (headerName != null || jsonPath == null || !jsonPath.matches(DEFINITE_JSON_PATH)
                        || !JsonPath.isPathDefinite(jsonPath)) {
                    throw new IllegalArgumentException("BODY extraction requires a definite JSONPath");
                }
            } else if (!"HEADER".equals(source) || jsonPath != null || headerName == null
                    || !headerName.matches("[!#$%&'*+.^_`|~0-9A-Za-z-]+")) {
                throw new IllegalArgumentException("HEADER extraction requires a valid headerName");
            }
        }

        private ObjectNode toJson() {
            ObjectNode output = NODES.objectNode().put("variableName", variableName).put("source", source);
            if (jsonPath != null) {
                output.put("jsonPath", jsonPath);
            }
            if (headerName != null) {
                output.put("headerName", headerName);
            }
            return output;
        }
    }

    private record PreparedStep(TestCaseEntity testCase, int orderIndex, JsonNode request, ArrayNode extractions,
                                JsonNode originalRequest) {
    }
}
