package com.platform.service;

import com.platform.dto.suite.AddTestCaseToSuiteRequest;
import com.platform.dto.suite.TestSuiteRequest;
import com.platform.dto.suite.TestSuiteResponse;
import com.platform.dto.testcase.TestCaseDto;
import com.platform.entity.TestCaseEntity;
import com.platform.entity.TestSuiteEntity;
import com.platform.entity.TestSuiteTestCaseEntity;
import com.platform.exception.BadRequestException;
import com.platform.exception.ConflictException;
import com.platform.exception.ResourceNotFoundException;
import com.platform.repository.TestCaseRepository;
import com.platform.repository.TestSuiteRepository;
import com.platform.repository.TestSuiteTestCaseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TestSuiteService {

    private final TestSuiteRepository testSuiteRepository;
    private final TestSuiteTestCaseRepository suiteTestCaseRepository;
    private final TestCaseRepository testCaseRepository;
    private final ProjectService projectService;

    public TestSuiteService(
            TestSuiteRepository testSuiteRepository,
            TestSuiteTestCaseRepository suiteTestCaseRepository,
            TestCaseRepository testCaseRepository,
            ProjectService projectService
    ) {
        this.testSuiteRepository = testSuiteRepository;
        this.suiteTestCaseRepository = suiteTestCaseRepository;
        this.testCaseRepository = testCaseRepository;
        this.projectService = projectService;
    }

    @Transactional
    public TestSuiteResponse createSuite(UUID projectId, TestSuiteRequest request, UUID userId) {
        projectService.getAccessibleProject(projectId, userId);
        projectService.requireWriteAccess(projectId, userId);

        TestSuiteEntity suite = TestSuiteEntity.builder()
                .projectId(projectId)
                .name(request.getName().trim())
                .description(request.getDescription())
                .build();

        TestSuiteEntity saved = testSuiteRepository.save(suite);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<TestSuiteResponse> getSuitesByProject(UUID projectId, UUID userId) {
        projectService.getAccessibleProject(projectId, userId);
        List<TestSuiteEntity> suites = testSuiteRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        return suites.stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public TestSuiteResponse getSuiteById(UUID suiteId, UUID userId) {
        TestSuiteEntity suite = getAccessibleSuite(suiteId, userId);
        return toResponse(suite);
    }

    @Transactional
    public TestSuiteResponse updateSuite(UUID suiteId, TestSuiteRequest request, UUID userId) {
        TestSuiteEntity suite = getAccessibleSuite(suiteId, userId);
        projectService.requireWriteAccess(suite.getProjectId(), userId);

        suite.setName(request.getName().trim());
        if (request.getDescription() != null) {
            suite.setDescription(request.getDescription());
        }

        TestSuiteEntity updated = testSuiteRepository.save(suite);
        return toResponse(updated);
    }

    @Transactional
    public void deleteSuite(UUID suiteId, UUID userId) {
        TestSuiteEntity suite = getAccessibleSuite(suiteId, userId);
        projectService.requireWriteAccess(suite.getProjectId(), userId);
        suiteTestCaseRepository.deleteBySuiteId(suiteId);
        testSuiteRepository.delete(suite);
    }

    @Transactional
    public void addTestCaseToSuite(UUID suiteId, AddTestCaseToSuiteRequest request, UUID userId) {
        TestSuiteEntity suite = getAccessibleSuite(suiteId, userId);
        projectService.requireWriteAccess(suite.getProjectId(), userId);

        TestCaseEntity testCase = testCaseRepository.findById(request.getTestCaseId())
                .orElseThrow(() -> new ResourceNotFoundException("TestCase not found with id: " + request.getTestCaseId()));

        if (testCase.getProjectId() != null && !testCase.getProjectId().equals(suite.getProjectId())) {
            throw new BadRequestException("TestCase does not belong to the same project as the TestSuite");
        }

        if (suiteTestCaseRepository.existsBySuiteIdAndTestCaseId(suiteId, request.getTestCaseId())) {
            throw new ConflictException("TestCase is already a member of this TestSuite");
        }

        int orderIndex = request.getOrderIndex() != null ? request.getOrderIndex()
                : (int) suiteTestCaseRepository.countBySuiteId(suiteId);

        TestSuiteTestCaseEntity membership = TestSuiteTestCaseEntity.builder()
                .suiteId(suiteId)
                .testCaseId(request.getTestCaseId())
                .orderIndex(orderIndex)
                .build();

        suiteTestCaseRepository.save(membership);
    }

    @Transactional
    public void removeTestCaseFromSuite(UUID suiteId, UUID testCaseId, UUID userId) {
        TestSuiteEntity suite = getAccessibleSuite(suiteId, userId);
        projectService.requireWriteAccess(suite.getProjectId(), userId);

        boolean inJoinTable = suiteTestCaseRepository.existsBySuiteIdAndTestCaseId(suiteId, testCaseId);
        TestCaseEntity testCase = testCaseRepository.findById(testCaseId).orElse(null);
        boolean inLegacyColumn = testCase != null && suiteId.equals(testCase.getSuiteId());

        if (!inJoinTable && !inLegacyColumn) {
            throw new ResourceNotFoundException("TestCase is not a member of this TestSuite");
        }
        if (inJoinTable) {
            suiteTestCaseRepository.deleteBySuiteIdAndTestCaseId(suiteId, testCaseId);
        }
        if (inLegacyColumn) {
            testCase.setSuiteId(null);
            testCaseRepository.save(testCase);
        }
    }

    @Transactional(readOnly = true)
    public List<TestCaseDto> getTestCasesInSuite(UUID suiteId, UUID userId) {
        getAccessibleSuite(suiteId, userId);
        List<TestCaseEntity> cases = testCaseRepository.findByTestSuiteIdJoined(suiteId);

        // Fallback to legacy suite_id on test_cases table if join table is empty
        if (cases.isEmpty()) {
            cases = testCaseRepository.findBySuiteIdOrderByOrderIndexAsc(suiteId);
        }

        return cases.stream().map(this::toTestCaseDto).collect(Collectors.toList());
    }

    public TestSuiteEntity getAccessibleSuite(UUID suiteId, UUID userId) {
        TestSuiteEntity suite = testSuiteRepository.findById(suiteId)
                .orElseThrow(() -> new ResourceNotFoundException("TestSuite not found with id: " + suiteId));
        projectService.getAccessibleProject(suite.getProjectId(), userId);
        return suite;
    }

    private TestSuiteResponse toResponse(TestSuiteEntity entity) {
        long count = suiteTestCaseRepository.countBySuiteId(entity.getId());
        if (count == 0) {
            count = testCaseRepository.findBySuiteIdOrderByOrderIndexAsc(entity.getId()).size();
        }

        return TestSuiteResponse.builder()
                .id(entity.getId())
                .projectId(entity.getProjectId())
                .name(entity.getName())
                .description(entity.getDescription())
                .testCaseCount((int) count)
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    private TestCaseDto toTestCaseDto(TestCaseEntity entity) {
        return TestCaseDto.builder()
                .id(entity.getId())
                .projectId(entity.getProjectId())
                .suiteId(entity.getSuiteId())
                .operationId(entity.getOperationId())
                .name(entity.getName())
                .testType(entity.getTestType())
                .requestTemplate(entity.getRequestTemplate())
                .assertionRules(entity.getAssertionRules())
                .extractionRules(entity.getExtractionRules())
                .orderIndex(entity.getOrderIndex())
                .isActive(entity.getIsActive())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
