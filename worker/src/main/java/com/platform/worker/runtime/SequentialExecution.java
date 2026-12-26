package com.platform.worker.runtime;

import com.fasterxml.jackson.databind.JsonNode;
import com.platform.worker.assertion.AssertionEngine;
import com.platform.worker.model.AssertionRule;
import com.platform.worker.model.HttpResponseData;
import com.platform.worker.model.ResolvedHttpRequest;
import com.platform.worker.model.TestCaseRequest;
import com.platform.worker.runner.RequestUriBuilder;
import org.springframework.http.HttpMethod;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Bộ điều phối chạy tuần tự từng bước (Test Case) bên trong một Test Suite.
 * Hỗ trợ cả chế độ gom toàn bộ kết quả (execute) lẫn chế độ trả kết quả từng bước theo thời gian thực (executeStream).
 * Đảm bảo mỗi lần chạy có một RuntimeContext riêng để các phiên chạy song song không bao giờ ghi đè biến nối chuỗi của nhau.
 */
public final class SequentialExecution {
    private final BiFunction<ResolvedHttpRequest, Duration, Mono<HttpResponseData>> runner;
    private final VariableResolver resolver = new VariableResolver();
    private final ResponseExtractor extractor = new ResponseExtractor();
    private final RequestUriBuilder uris = new RequestUriBuilder();
    private final AssertionEngine assertions = new AssertionEngine();

    public SequentialExecution(BiFunction<ResolvedHttpRequest, Duration, Mono<HttpResponseData>> runner) {
        if (runner == null) {
            throw new IllegalArgumentException("HTTP runner is required");
        }
        this.runner = runner;
    }

    public Mono<List<StepResult>> execute(String baseUrl, Map<String, JsonNode> variables,
                                         List<Step> steps, Duration timeout, boolean stopOnFirstFailure) {
        return executeStream(baseUrl, variables, steps, timeout, stopOnFirstFailure)
                .collectList()
                .map(List::copyOf);
    }

    /**
     * Chạy tuần tự danh sách bước theo orderIndex và phát ra StepResult ngay khi từng bước hoàn tất.
     * - Kiểm tra tính duy nhất của stepId và orderIndex trước khi chạy.
     * - Bọc trong Flux.defer để mỗi lần chạy tạo một RuntimeContext mới hoàn toàn độc lập.
     * - Dùng concatMap (không dùng flatMap) để bảo đảm Bước 1 hoàn thành và trích xong biến mới chạy tiếp Bước 2.
     */
    public Flux<StepResult> executeStream(String baseUrl, Map<String, JsonNode> variables,
                                          List<Step> steps, Duration timeout, boolean stopOnFirstFailure) {
        if (baseUrl == null || baseUrl.isBlank() || steps == null || timeout == null
                || timeout.isZero() || timeout.isNegative()
                || timeout.compareTo(Duration.ofNanos(Long.MAX_VALUE)) > 0) {
            throw new IllegalArgumentException("Execution requires base URL, steps and a valid timeout");
        }
        var initial = new RuntimeContext(variables);
        var variableNames = List.copyOf(variables.keySet());
        var ids = new HashSet<String>();
        var indexes = new HashSet<Integer>();
        var snapshot = List.copyOf(steps);
        for (var step : snapshot) {
            if (step.id() == null || step.id().isBlank() || !ids.add(step.id()) || !indexes.add(step.orderIndex())) {
                throw new IllegalArgumentException("Steps require unique non-blank ids and unique order indexes");
            }
        }
        // Sắp xếp đúng thứ tự thực thi tăng dần theo orderIndex
        var ordered = snapshot.stream().sorted(Comparator.comparingInt(Step::orderIndex)).toList();
        return Flux.defer(() -> {
            // Khởi tạo tờ giấy nháp RuntimeContext mới riêng cho phiên chạy này (copy biến môi trường ban đầu vào)
            var contextValues = new HashMap<String, JsonNode>();
            variableNames.forEach(key -> contextValues.put(key, initial.require(key)));
            var context = new RuntimeContext(contextValues);
            boolean[] stopped = {false};
            // concatMap bắt buộc chạy lần lượt từng bước 1 -> 2 -> 3 để giữ đúng thứ tự nối chuỗi API
            return Flux.fromIterable(ordered).concatMap(step -> {
                if (stopped[0]) {
                    // Nếu bật stopOnFirstFailure và bước trước đã lỗi -> đánh dấu các bước sau là SKIPPED
                    return Mono.just(new StepResult(step.id(), Status.SKIPPED, null, null, null,
                            "Skipped after previous step failure"));
                }
                return runStep(baseUrl, step, context, timeout).doOnNext(result -> {
                    if (stopOnFirstFailure && result.status() != Status.PASSED) {
                        stopped[0] = true;
                    }
                });
            });
        });
    }

    /**
     * Thực thi trọn vẹn một bước kiểm thử:
     * 1. Điền biến {{...}} vào URL, Header, Query, Body bằng VariableResolver.
     * 2. Ghép và mã hóa URI an toàn bằng RequestUriBuilder.
     * 3. Gửi HTTP request thực tế tới API đích.
     * 4. Chấm đủ toàn bộ Assertion bằng AssertionEngine.
     * 5. Chỉ khi đạt toàn bộ Assertion (PASSED) mới trích xuất biến nối chuỗi ghi vào RuntimeContext cho bước sau.
     */
    private Mono<StepResult> runStep(String baseUrl, Step step, RuntimeContext context, Duration timeout) {
        return Mono.defer(() -> {
            // Bước 1 & 2: Thế biến môi trường/nối chuỗi và dựng yêu cầu HTTP hoàn chỉnh
            var template = resolver.resolve(step.request(), context);
            var headers = new HashMap<String, List<String>>();
            template.headers().forEach((key, value) -> headers.put(key, List.of(value)));
            var request = new ResolvedHttpRequest(HttpMethod.valueOf(template.method()),
                    uris.build(resolver.text(baseUrl, context), template), headers, template.body());
            // Bước 3: Gửi yêu cầu HTTP tới API đích
            return runner.apply(request, timeout)
                    .switchIfEmpty(Mono.error(new IllegalStateException("HTTP runner returned no response")))
                    .map(response -> {
                        // Nếu lỗi tầng mạng / timeout -> đánh dấu ERROR (không đem đi chấm Assertion)
                        if (response.error() != null) {
                            return new StepResult(step.id(), Status.ERROR, request, response, null,
                                    "HTTP execution failed");
                        }
                        try {
                            // Bước 4: Chấm đủ tất cả quy tắc Assertion không dừng sớm
                            var evaluation = assertions.evaluate(step.assertions(), response);
                            if (!evaluation.passed()) {
                                // Có ít nhất 1 tiêu chí sai -> FAILED và KHÔNG trích xuất biến nối chuỗi
                                return new StepResult(step.id(), Status.FAILED, request, response, evaluation, null);
                            }
                            // Bước 5: Đạt hết Assertion -> trích xuất biến (JSONPath/Header) ghi vào RuntimeContext cho bước kế tiếp
                            context.putAll(extractor.extract(step.extractions(), response));
                            return new StepResult(step.id(), Status.PASSED, request, response, evaluation, null);
                        } catch (RuntimeException error) {
                            return new StepResult(step.id(), Status.ERROR, request, response, null,
                                    "Assertion or extraction could not complete");
                        }
                    }).onErrorResume(RuntimeException.class, error -> Mono.just(new StepResult(step.id(),
                            Status.ERROR, request, null, null, "HTTP execution could not complete")));
        }).onErrorResume(RuntimeException.class, error -> Mono.just(new StepResult(step.id(), Status.ERROR,
                null, null, null, "Request could not be resolved or executed")));
    }

    public record Step(String id, int orderIndex, TestCaseRequest request,
                       List<AssertionRule> assertions, List<ExtractionRule> extractions) {
        public Step {
            if (request == null || assertions == null || extractions == null) {
                throw new IllegalArgumentException("Step requires request, assertions and extractions");
            }
            assertions = List.copyOf(assertions);
            extractions = List.copyOf(extractions);
        }
    }

    public enum Status { PASSED, FAILED, ERROR, SKIPPED }

    /** Kết quả thô nội bộ của từng bước (chưa che bí mật); bắt buộc đi qua TestResultMapper trước khi lưu DB. */
    public record StepResult(String stepId, Status status, ResolvedHttpRequest request,
                             HttpResponseData response, AssertionEngine.Evaluation evaluation, String error) {
    }
}
