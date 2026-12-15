package com.platform.service;

import com.platform.entity.ApiOperationEntity;
import com.platform.entity.ApiSpecEntity;
import com.platform.entity.TestCaseEntity;
import com.platform.exception.ForbiddenException;
import com.platform.exception.ResourceNotFoundException;
import com.platform.openapi.OpenApiImportService;
import com.platform.repository.AiSuggestionRepository;
import com.platform.repository.ApiOperationRepository;
import com.platform.repository.ApiSpecRepository;
import com.platform.repository.TestCaseRepository;
import com.platform.repository.TestResultRepository;
import com.platform.repository.TestSuiteRepository;
import com.platform.repository.TestSuiteTestCaseRepository;
import com.platform.testgenerator.TestCaseChainService;
import com.platform.testgenerator.TestGeneratorService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpenApiPlatformServiceTest {

    @Mock
    private OpenApiImportService openApiImportService;
    @Mock
    private TestGeneratorService testGeneratorService;
    @Mock
    private TestCaseChainService testCaseChainService;
    @Mock
    private ProjectService projectService;
    @Mock
    private TestSuiteService testSuiteService;
    @Mock
    private TestCaseService testCaseService;
    @Mock
    private ApiSpecRepository apiSpecRepository;
    @Mock
    private ApiOperationRepository apiOperationRepository;
    @Mock
    private TestCaseRepository testCaseRepository;
    @Mock
    private TestSuiteRepository testSuiteRepository;
    @Mock
    private TestSuiteTestCaseRepository suiteTestCaseRepository;
    @Mock
    private AiSuggestionRepository aiSuggestionRepository;
    @Mock
    private TestResultRepository testResultRepository;
    @Mock
    private EntityManager entityManager;

    private OpenApiPlatformService openApiPlatformService;

    private UUID userId;
    private UUID projectId;
    private UUID specId;
    private UUID opId;
    private UUID tcId;

    @BeforeEach
    void setUp() {
        openApiPlatformService = new OpenApiPlatformService(
                openApiImportService,
                testGeneratorService,
                testCaseChainService,
                projectService,
                testSuiteService,
                testCaseService,
                apiSpecRepository,
                apiOperationRepository,
                testCaseRepository,
                testSuiteRepository,
                suiteTestCaseRepository,
                aiSuggestionRepository,
                testResultRepository,
                entityManager
        );
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        specId = UUID.randomUUID();
        opId = UUID.randomUUID();
        tcId = UUID.randomUUID();
    }

    @Test
    void deleteSpec_success_cascadesDependentsAndPreservesTestResults() {
        ApiSpecEntity spec = ApiSpecEntity.builder()
                .id(specId)
                .projectId(projectId)
                .title("Petstore")
                .format("JSON")
                .rawContent("{}")
                .build();
        ApiOperationEntity op = ApiOperationEntity.builder()
                .id(opId)
                .specId(specId)
                .method("GET")
                .path("/pet/{id}")
                .build();
        TestCaseEntity tc = TestCaseEntity.builder()
                .id(tcId)
                .projectId(projectId)
                .operationId(opId)
                .name("GET /pet/{id} - VALID")
                .build();

        when(apiSpecRepository.findById(specId)).thenReturn(Optional.of(spec));
        when(apiOperationRepository.findBySpecId(specId)).thenReturn(List.of(op));
        when(testCaseRepository.findByOperationIdIn(List.of(opId))).thenReturn(List.of(tc));

        openApiPlatformService.deleteSpec(specId, userId);

        InOrder order = inOrder(
                projectService,
                aiSuggestionRepository,
                testResultRepository,
                suiteTestCaseRepository,
                testCaseRepository,
                apiOperationRepository,
                apiSpecRepository,
                entityManager
        );
        order.verify(projectService).getAccessibleProject(projectId, userId);
        order.verify(projectService).requireWriteAccess(projectId, userId);
        order.verify(aiSuggestionRepository).deleteByOperationIdIn(List.of(opId));
        order.verify(testResultRepository).clearTestCaseReference(List.of(tcId));
        order.verify(suiteTestCaseRepository).deleteByTestCaseIdIn(List.of(tcId));
        order.verify(testCaseRepository).deleteAll(List.of(tc));
        order.verify(entityManager).flush();
        order.verify(apiOperationRepository).deleteAll(List.of(op));
        order.verify(entityManager).flush();
        order.verify(apiSpecRepository).delete(spec);
        order.verify(entityManager).flush();
    }

    @Test
    void deleteSpec_withoutOperations_deletesSpecCleanly() {
        ApiSpecEntity spec = ApiSpecEntity.builder()
                .id(specId)
                .projectId(projectId)
                .title("Empty Spec")
                .format("YAML")
                .rawContent("openapi: 3.0.3")
                .build();

        when(apiSpecRepository.findById(specId)).thenReturn(Optional.of(spec));
        when(apiOperationRepository.findBySpecId(specId)).thenReturn(List.of());

        openApiPlatformService.deleteSpec(specId, userId);

        verify(aiSuggestionRepository, never()).deleteByOperationIdIn(any());
        verify(testCaseRepository, never()).findByOperationIdIn(any());
        verify(apiSpecRepository).delete(spec);
        verify(entityManager).flush();
    }

    @Test
    void deleteSpec_notFound_throwsResourceNotFound() {
        when(apiSpecRepository.findById(specId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> openApiPlatformService.deleteSpec(specId, userId));
        verify(apiSpecRepository, never()).delete(any());
    }

    @Test
    void deleteSpec_viewerRole_throwsForbidden() {
        ApiSpecEntity spec = ApiSpecEntity.builder()
                .id(specId)
                .projectId(projectId)
                .title("Petstore")
                .format("JSON")
                .rawContent("{}")
                .build();

        when(apiSpecRepository.findById(specId)).thenReturn(Optional.of(spec));
        doThrow(new ForbiddenException("Viewers have read-only access to this project"))
                .when(projectService).requireWriteAccess(projectId, userId);

        assertThrows(ForbiddenException.class, () -> openApiPlatformService.deleteSpec(specId, userId));
        verify(apiSpecRepository, never()).delete(any());
        verify(apiOperationRepository, never()).findBySpecId(any());
    }
}
