package com.platform.service;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.platform.dto.testcase.CreateTestCaseRequest;
import com.platform.dto.testcase.TestCaseDto;
import com.platform.entity.TestCaseEntity;
import com.platform.repository.TestCaseRepository;
import com.platform.repository.TestSuiteTestCaseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TestCaseServiceTest {

    @Mock
    private TestCaseRepository testCaseRepository;
    @Mock
    private TestSuiteTestCaseRepository suiteTestCaseRepository;
    @Mock
    private ProjectService projectService;

    private TestCaseService testCaseService;

    @BeforeEach
    void setUp() {
        testCaseService = new TestCaseService(testCaseRepository, suiteTestCaseRepository, projectService);
    }

    @Test
    void updateTestCase_updatesFieldsAndEnforcesWriteAccess() {
        UUID projectId = UUID.randomUUID();
        UUID tcId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        TestCaseEntity existing = TestCaseEntity.builder()
                .id(tcId)
                .projectId(projectId)
                .name("Old Name")
                .testType("VALID")
                .requestTemplate(JsonNodeFactory.instance.objectNode().put("method", "GET").put("path", "/old"))
                .unchainedRequest(JsonNodeFactory.instance.objectNode().put("method", "GET").put("path", "/stale"))
                .assertionRules(JsonNodeFactory.instance.arrayNode())
                .isActive(true)
                .build();

        when(testCaseRepository.findById(tcId)).thenReturn(Optional.of(existing));
        when(testCaseRepository.save(any(TestCaseEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateTestCaseRequest updateReq = CreateTestCaseRequest.builder()
                .name("Updated Name")
                .testType("BOUNDARY")
                .requestTemplate(JsonNodeFactory.instance.objectNode().put("method", "POST").put("path", "/new"))
                .assertionRules(JsonNodeFactory.instance.arrayNode())
                .isActive(false)
                .build();

        TestCaseDto updated = testCaseService.updateTestCase(tcId, updateReq, userId);

        verify(projectService).requireWriteAccess(projectId, userId);
        assertEquals("Updated Name", updated.getName());
        assertEquals("BOUNDARY", updated.getTestType());
        assertEquals("/new", updated.getRequestTemplate().path("path").asText());
        assertFalse(updated.getIsActive());
        assertNull(existing.getUnchainedRequest());
    }
}
