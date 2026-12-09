package com.platform.service;

import com.platform.dto.variable.EnvironmentVariableRequest;
import com.platform.dto.variable.EnvironmentVariableResponse;
import com.platform.entity.EnvironmentEntity;
import com.platform.entity.EnvironmentVariableEntity;
import com.platform.exception.ConflictException;
import com.platform.exception.ResourceNotFoundException;
import com.platform.repository.EnvironmentVariableRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class EnvironmentVariableService {

    private final EnvironmentVariableRepository variableRepository;
    private final EnvironmentService environmentService;
    private final ProjectService projectService;

    public EnvironmentVariableService(
            EnvironmentVariableRepository variableRepository,
            EnvironmentService environmentService,
            ProjectService projectService
    ) {
        this.variableRepository = variableRepository;
        this.environmentService = environmentService;
        this.projectService = projectService;
    }

    @Transactional
    public EnvironmentVariableResponse createVariable(UUID envId, EnvironmentVariableRequest request, UUID userId) {
        EnvironmentEntity env = environmentService.getAccessibleEnvironment(envId, userId);
        projectService.requireWriteAccess(env.getProjectId(), userId);

        String key = request.getKey().trim();
        if (variableRepository.existsByEnvironmentIdAndKey(envId, key)) {
            throw new ConflictException("Variable with key '" + key + "' already exists in this environment");
        }

        EnvironmentVariableEntity entity = EnvironmentVariableEntity.builder()
                .environmentId(envId)
                .key(key)
                .value(request.getValue())
                .isSecret(Boolean.TRUE.equals(request.getIsSecret()))
                .build();

        EnvironmentVariableEntity saved = variableRepository.save(entity);
        return toResponse(saved, false);
    }

    @Transactional(readOnly = true)
    public List<EnvironmentVariableResponse> getVariablesByEnvironment(UUID envId, UUID userId, boolean revealSecrets) {
        EnvironmentEntity env = environmentService.getAccessibleEnvironment(envId, userId);
        if (revealSecrets) {
            projectService.requireWriteAccess(env.getProjectId(), userId);
        }
        List<EnvironmentVariableEntity> vars = variableRepository.findByEnvironmentIdOrderByKeyAsc(envId);
        return vars.stream().map(v -> toResponse(v, revealSecrets)).collect(Collectors.toList());
    }

    @Transactional
    public EnvironmentVariableResponse updateVariable(UUID varId, EnvironmentVariableRequest request, UUID userId) {
        EnvironmentVariableEntity variable = getAccessibleVariable(varId, userId);
        EnvironmentEntity env = environmentService.getAccessibleEnvironment(variable.getEnvironmentId(), userId);
        projectService.requireWriteAccess(env.getProjectId(), userId);

        String newKey = request.getKey().trim();
        if (!variable.getKey().equalsIgnoreCase(newKey) &&
                variableRepository.existsByEnvironmentIdAndKey(variable.getEnvironmentId(), newKey)) {
            throw new ConflictException("Variable with key '" + newKey + "' already exists in this environment");
        }

        variable.setKey(newKey);
        // If frontend didn't change secret value (sent mask '********'), don't overwrite with '********'
        if (!Boolean.TRUE.equals(variable.getIsSecret()) || !request.getValue().equals("********")) {
            variable.setValue(request.getValue());
        }
        if (request.getIsSecret() != null) {
            variable.setIsSecret(request.getIsSecret());
        }

        EnvironmentVariableEntity updated = variableRepository.save(variable);
        return toResponse(updated, false);
    }

    @Transactional
    public void deleteVariable(UUID varId, UUID userId) {
        EnvironmentVariableEntity variable = getAccessibleVariable(varId, userId);
        EnvironmentEntity env = environmentService.getAccessibleEnvironment(variable.getEnvironmentId(), userId);
        projectService.requireWriteAccess(env.getProjectId(), userId);
        variableRepository.delete(variable);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getRawVariablesMap(UUID envId) {
        List<EnvironmentVariableEntity> vars = variableRepository.findByEnvironmentIdOrderByKeyAsc(envId);
        Map<String, Object> result = new HashMap<>();
        for (EnvironmentVariableEntity var : vars) {
            result.put(var.getKey(), var.getValue());
        }
        return result;
    }

    public EnvironmentVariableEntity getAccessibleVariable(UUID varId, UUID userId) {
        EnvironmentVariableEntity variable = variableRepository.findById(varId)
                .orElseThrow(() -> new ResourceNotFoundException("Variable not found with id: " + varId));
        environmentService.getAccessibleEnvironment(variable.getEnvironmentId(), userId);
        return variable;
    }

    private EnvironmentVariableResponse toResponse(EnvironmentVariableEntity entity, boolean revealSecrets) {
        String displayValue = entity.getValue();
        if (Boolean.TRUE.equals(entity.getIsSecret()) && !revealSecrets) {
            displayValue = "********";
        }

        return EnvironmentVariableResponse.builder()
                .id(entity.getId())
                .environmentId(entity.getEnvironmentId())
                .key(entity.getKey())
                .value(displayValue)
                .isSecret(entity.getIsSecret())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
