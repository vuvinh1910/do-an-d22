package com.platform.service;

import com.platform.dto.testcase.CreateTestCaseRequest;
import com.platform.dto.testcase.TestCaseDto;
import com.platform.entity.TestCaseEntity;
import com.platform.entity.TestSuiteTestCaseEntity;
import com.platform.exception.ResourceNotFoundException;
import com.platform.repository.TestCaseRepository;
import com.platform.repository.TestSuiteTestCaseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TestCaseService {

    private final TestCaseRepository testCaseRepository;
    private final TestSuiteTestCaseRepository suiteTestCaseRepository;
    private final ProjectService projectService;

    public TestCaseService(
            TestCaseRepository testCaseRepository,
            TestSuiteTestCaseRepository suiteTestCaseRepository,
            ProjectService projectService
    ) {
        this.testCaseRepository = testCaseRepository;
        this.suiteTestCaseRepository = suiteTestCaseRepository;
        this.projectService = projectService;
    }

    @Transactional
    public TestCaseDto createTestCase(UUID projectId, CreateTestCaseRequest request, UUID userId) {
        projectService.getAccessibleProject(projectId, userId);
        projectService.requireWriteAccess(projectId, userId);

        TestCaseEntity entity = TestCaseEntity.builder()
                .projectId(projectId)
                .suiteId(request.getSuiteId())
                .operationId(request.getOperationId())
                .name(request.getName().trim())
                .testType(request.getTestType().trim().toUpperCase())
                .requestTemplate(request.getRequestTemplate())
                .assertionRules(request.getAssertionRules())
                .extractionRules(request.getExtractionRules())
                .orderIndex(request.getOrderIndex() != null ? request.getOrderIndex() : 0)
                .isActive(request.getIsActive() != null ? request.getIsActive() : true)
                .build();

        TestCaseEntity saved = testCaseRepository.save(entity);

        // If suiteId provided, also link in test_suite_test_cases
        if (request.getSuiteId() != null) {
            TestSuiteTestCaseEntity join = TestSuiteTestCaseEntity.builder()
                    .suiteId(request.getSuiteId())
                    .testCaseId(saved.getId())
                    .orderIndex(saved.getOrderIndex())
                    .build();
            suiteTestCaseRepository.save(join);
        }

        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<TestCaseDto> getTestCasesByProject(UUID projectId, UUID userId) {
        projectService.getAccessibleProject(projectId, userId);
        List<TestCaseEntity> cases = testCaseRepository.findByProjectIdOrderByOrderIndexAscCreatedAtAsc(projectId);
        return cases.stream().map(this::toDto).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public TestCaseDto getTestCaseById(UUID testCaseId, UUID userId) {
        TestCaseEntity entity = getAccessibleTestCase(testCaseId, userId);
        return toDto(entity);
    }

    @Transactional
    public TestCaseDto updateTestCase(UUID testCaseId, CreateTestCaseRequest request, UUID userId) {
        TestCaseEntity entity = getAccessibleTestCase(testCaseId, userId);
        if (entity.getProjectId() != null) {
            projectService.requireWriteAccess(entity.getProjectId(), userId);
        }

        if (request.getName() != null && !request.getName().isBlank()) {
            entity.setName(request.getName().trim());
        }
        if (request.getTestType() != null && !request.getTestType().isBlank()) {
            entity.setTestType(request.getTestType().trim().toUpperCase());
        }
        if (request.getRequestTemplate() != null) {
            entity.setRequestTemplate(request.getRequestTemplate());
            entity.setUnchainedRequest(null);
        }
        if (request.getAssertionRules() != null) {
            entity.setAssertionRules(request.getAssertionRules());
        }
        if (request.getExtractionRules() != null) {
            entity.setExtractionRules(request.getExtractionRules());
        }
        if (request.getOrderIndex() != null) {
            entity.setOrderIndex(request.getOrderIndex());
        }
        if (request.getIsActive() != null) {
            entity.setIsActive(request.getIsActive());
        }

        TestCaseEntity saved = testCaseRepository.save(entity);
        return toDto(saved);
    }

    @Transactional
    public void deleteTestCase(UUID testCaseId, UUID userId) {
        TestCaseEntity entity = getAccessibleTestCase(testCaseId, userId);
        if (entity.getProjectId() != null) {
            projectService.requireWriteAccess(entity.getProjectId(), userId);
        }
        testCaseRepository.delete(entity);
    }

    public TestCaseEntity getAccessibleTestCase(UUID testCaseId, UUID userId) {
        TestCaseEntity entity = testCaseRepository.findById(testCaseId)
                .orElseThrow(() -> new ResourceNotFoundException("TestCase not found with id: " + testCaseId));
        if (entity.getProjectId() != null) {
            projectService.getAccessibleProject(entity.getProjectId(), userId);
        }
        return entity;
    }

    private TestCaseDto toDto(TestCaseEntity entity) {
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
