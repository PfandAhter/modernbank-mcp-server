package com.modernbank.mcp_server.service.impl;

import com.modernbank.mcp_server.api.request.CreateFunctionDeclarationRequest;
import com.modernbank.mcp_server.api.request.CreateToolRequest;
import com.modernbank.mcp_server.api.request.UpdateToolRequest;
import com.modernbank.mcp_server.api.response.FunctionDeclarationResponse;
import com.modernbank.mcp_server.api.response.ToolResponse;
import com.modernbank.mcp_server.entity.FunctionDeclarationEntity;
import com.modernbank.mcp_server.entity.ToolEntity;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;

@Component
public class ToolMapper {

    public ToolResponse toResponse(ToolEntity entity) {
        if (entity == null) {
            return null;
        }

        return ToolResponse.builder()
                .id(entity.getId())
                .name(entity.getName())
                .description(entity.getDescription())
                .enabled(entity.isEnabled())
                .functionDeclarations(entity.getFunctionDeclarations().stream()
                        .map(this::toFunctionDeclarationResponse)
                        .collect(Collectors.toList()))
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    public FunctionDeclarationResponse toFunctionDeclarationResponse(FunctionDeclarationEntity entity) {
        if (entity == null) {
            return null;
        }

        return FunctionDeclarationResponse.builder()
                .id(entity.getId())
                .name(entity.getName())
                .description(entity.getDescription())
                .parametersJson(entity.getParametersJson())
                .requiredFields(entity.getRequiredFields())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    public ToolEntity toEntity(CreateToolRequest request) {
        ToolEntity entity = ToolEntity.builder()
                .name(request.getName())
                .description(request.getDescription())
                .enabled(request.isEnabled())
                .build();

        if (request.getFunctionDeclarations() != null) {
            request.getFunctionDeclarations().forEach(fdRequest -> {
                FunctionDeclarationEntity fd = toFunctionDeclarationEntity(fdRequest);
                entity.addFunctionDeclaration(fd);
            });
        }

        return entity;
    }

    public FunctionDeclarationEntity toFunctionDeclarationEntity(CreateFunctionDeclarationRequest request) {
        return FunctionDeclarationEntity.builder()
                .name(request.getName())
                .description(request.getDescription())
                .parametersJson(request.getParametersJson())
                .requiredFields(request.getRequiredFields())
                .build();
    }

    public void updateEntityFromRequest(ToolEntity entity, UpdateToolRequest request) {
        if (request.getName() != null) {
            entity.setName(request.getName());
        }
        if (request.getDescription() != null) {
            entity.setDescription(request.getDescription());
        }
        if (request.getEnabled() != null) {
            entity.setEnabled(request.getEnabled());
        }
    }
}
