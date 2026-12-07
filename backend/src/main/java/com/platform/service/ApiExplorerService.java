package com.platform.service;

import com.platform.dto.explorer.ApiOperationDto;
import com.platform.dto.explorer.ApiSpecDto;
import com.platform.entity.ApiOperationEntity;
import com.platform.entity.ApiSpecEntity;
import com.platform.exception.ResourceNotFoundException;
import com.platform.repository.ApiOperationRepository;
import com.platform.repository.ApiSpecRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ApiExplorerService {

    private final ApiSpecRepository apiSpecRepository;
    private final ApiOperationRepository apiOperationRepository;
    private final ProjectService projectService;

    public ApiExplorerService(
            ApiSpecRepository apiSpecRepository,
            ApiOperationRepository apiOperationRepository,
            ProjectService projectService
    ) {
        this.apiSpecRepository = apiSpecRepository;
        this.apiOperationRepository = apiOperationRepository;
        this.projectService = projectService;
    }

    @Transactional(readOnly = true)
    public List<ApiSpecDto> getSpecsByProject(UUID projectId, UUID userId) {
        projectService.getAccessibleProject(projectId, userId);
        List<ApiSpecEntity> specs = apiSpecRepository.findByProjectId(projectId);
        return specs.stream().map(spec -> {
            int opCount = apiOperationRepository.findBySpecId(spec.getId()).size();
            return ApiSpecDto.builder()
                    .id(spec.getId())
                    .projectId(spec.getProjectId())
                    .title(spec.getTitle())
                    .version(spec.getVersion())
                    .format(spec.getFormat())
                    .operationCount(opCount)
                    .createdAt(spec.getCreatedAt())
                    .build();
        }).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ApiOperationDto> getOperationsBySpec(UUID specId, UUID userId) {
        ApiSpecEntity spec = apiSpecRepository.findById(specId)
                .orElseThrow(() -> new ResourceNotFoundException("API Spec not found with id: " + specId));
        projectService.getAccessibleProject(spec.getProjectId(), userId);

        return apiOperationRepository.findBySpecId(specId).stream()
                .map(this::toOperationDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ApiOperationDto> getOperationsByProject(UUID projectId, UUID userId) {
        projectService.getAccessibleProject(projectId, userId);
        List<ApiSpecEntity> specs = apiSpecRepository.findByProjectId(projectId);
        List<ApiOperationDto> result = new ArrayList<>();
        for (ApiSpecEntity spec : specs) {
            apiOperationRepository.findBySpecId(spec.getId()).stream()
                    .map(this::toOperationDto)
                    .forEach(result::add);
        }
        return result;
    }

    private ApiOperationDto toOperationDto(ApiOperationEntity op) {
        return ApiOperationDto.builder()
                .id(op.getId())
                .specId(op.getSpecId())
                .method(op.getMethod())
                .path(op.getPath())
                .operationId(op.getOperationId())
                .summary(op.getSummary())
                .parameters(op.getParameters())
                .requestSchema(op.getRequestSchema())
                .responsesSchema(op.getResponsesSchema())
                .security(op.getSecurity())
                .createdAt(op.getCreatedAt())
                .build();
    }
}
