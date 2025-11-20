package com.modernbank.mcp_server.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.modernbank.mcp_server.api.request.CreateFunctionDeclarationRequest;
import com.modernbank.mcp_server.api.request.CreateToolRequest;
import com.modernbank.mcp_server.api.request.UpdateToolRequest;
import com.modernbank.mcp_server.api.response.FunctionDeclarationResponse;
import com.modernbank.mcp_server.api.response.ToolResponse;
import com.modernbank.mcp_server.entity.FunctionDeclarationEntity;
import com.modernbank.mcp_server.entity.ToolEntity;
import com.modernbank.mcp_server.exception.DuplicateResourceException;
import com.modernbank.mcp_server.exception.InvalidRequestException;
import com.modernbank.mcp_server.exception.ResourceNotFoundException;
import com.modernbank.mcp_server.repository.FunctionDeclarationRepository;
import com.modernbank.mcp_server.repository.ToolRepository;
import com.modernbank.mcp_server.service.ToolsService;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional

public class ToolsServiceImpl implements ToolsService {
    private final ToolRepository toolRepository;
    private final FunctionDeclarationRepository functionDeclarationRepository;
    private final ToolMapper toolMapper;

    /**
     * Tüm tool'ları listeler
     */
    @Transactional(readOnly = true)
    public List<ToolResponse> getAllTools() {
        log.info("Fetching all tools");
        return toolRepository.findAll().stream()
                .map(toolMapper::toResponse)
                .collect(Collectors.toList());
    }

    /**
     * Sadece aktif tool'ları listeler
     */
    @Transactional(readOnly = true)
    public List<ToolResponse> getEnabledTools() {
        log.info("Fetching enabled tools");
        return toolRepository.findByEnabledTrue().stream()
                .map(toolMapper::toResponse)
                .collect(Collectors.toList());
    }

    /**
     * ID'ye göre tool getirir
     */
    @Transactional(readOnly = true)
    public ToolResponse getToolById(String id) {
        log.info("Fetching tool by id: {}", id);
        ToolEntity entity = toolRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tool not found with id: " + id));
        return toolMapper.toResponse(entity);
    }

    /**
     * İsme göre tool getirir
     */
    @Transactional(readOnly = true)
    public ToolResponse getToolByName(String name) {
        log.info("Fetching tool by name: {}", name);
        ToolEntity entity = toolRepository.findByName(name)
                .orElseThrow(() -> new ResourceNotFoundException("Tool not found with name: " + name));
        return toolMapper.toResponse(entity);
    }

    /**
     * Yeni tool oluşturur
     */
    public ToolResponse createTool(CreateToolRequest request) {
        log.info("Creating new tool with name: {}", request.getName());

        // İsim kontrolü
        if (toolRepository.existsByName(request.getName())) {
            throw new DuplicateResourceException("Tool already exists with name: " + request.getName());
        }

        // JSON validation
        validateFunctionDeclarations(request.getFunctionDeclarations());

        ToolEntity entity = toolMapper.toEntity(request);
        ToolEntity savedEntity = toolRepository.save(entity);

        log.info("Tool created successfully with id: {}", savedEntity.getId());
        return toolMapper.toResponse(savedEntity);
    }

    /**
     * Tool günceller
     */
    public ToolResponse updateTool(String id, UpdateToolRequest request) {
        log.info("Updating tool with id: {}", id);

        ToolEntity entity = toolRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tool not found with id: " + id));

        // İsim değişiyorsa ve başka bir tool'da kullanılıyorsa hata fırlat
        if (request.getName() != null && !request.getName().equals(entity.getName())) {
            if (toolRepository.existsByName(request.getName())) {
                throw new DuplicateResourceException("Tool already exists with name: " + request.getName());
            }
        }

        toolMapper.updateEntityFromRequest(entity, request);

        // Function declarations güncelleme
        if (request.getFunctionDeclarations() != null) {
            validateFunctionDeclarations(request.getFunctionDeclarations());

            // Eski function declarations'ları temizle
            entity.getFunctionDeclarations().clear();

            // Yeni function declarations'ları ekle
            request.getFunctionDeclarations().forEach(fdRequest -> {
                FunctionDeclarationEntity fd = toolMapper.toFunctionDeclarationEntity(fdRequest);
                entity.addFunctionDeclaration(fd);
            });
        }

        ToolEntity updatedEntity = toolRepository.save(entity);
        log.info("Tool updated successfully with id: {}", id);
        return toolMapper.toResponse(updatedEntity);
    }

    /**
     * Tool siler
     */
    public void deleteTool(String id) {
        log.info("Deleting tool with id: {}", id);

        if (!toolRepository.existsById(id)) {
            throw new ResourceNotFoundException("Tool not found with id: " + id);
        }

        toolRepository.deleteById(id);
        log.info("Tool deleted successfully with id: {}", id);
    }

    /**
     * Tool'u aktif/pasif yapar
     */
    public ToolResponse toggleToolStatus(String id, boolean enabled) {
        log.info("Toggling tool status for id: {} to {}", id, enabled);

        ToolEntity entity = toolRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tool not found with id: " + id));

        entity.setEnabled(enabled);
        ToolEntity updatedEntity = toolRepository.save(entity);

        log.info("Tool status toggled successfully");
        return toolMapper.toResponse(updatedEntity);
    }

    /**
     * Belirli bir tool'a yeni function declaration ekler
     */
    public ToolResponse addFunctionDeclaration(String toolId, CreateFunctionDeclarationRequest request) {
        log.info("Adding function declaration to tool: {}", toolId);

        ToolEntity tool = toolRepository.findById(toolId)
                .orElseThrow(() -> new ResourceNotFoundException("Tool not found with id: " + toolId));

        // İsim kontrolü (aynı tool içinde)
        boolean exists = tool.getFunctionDeclarations().stream()
                .anyMatch(fd -> fd.getName().equals(request.getName()));

        if (exists) {
            throw new DuplicateResourceException(
                    "Function declaration already exists with name: " + request.getName());
        }

        // JSON validation
        validateParametersJson(request.getParametersJson());

        FunctionDeclarationEntity fd = toolMapper.toFunctionDeclarationEntity(request);
        tool.addFunctionDeclaration(fd);

        ToolEntity savedTool = toolRepository.save(tool);
        log.info("Function declaration added successfully");
        return toolMapper.toResponse(savedTool);
    }

    /**
     * Function declaration siler
     */
    public void deleteFunctionDeclaration(UUID functionId) {
        log.info("Deleting function declaration with id: {}", functionId);

        if (!functionDeclarationRepository.existsById(functionId)) {
            throw new ResourceNotFoundException("Function declaration not found with id: " + functionId);
        }

        functionDeclarationRepository.deleteById(functionId);
        log.info("Function declaration deleted successfully");
    }

    /**
     * Belirli bir tool'un tüm function declarations'larını getirir
     */
    @Transactional(readOnly = true)
    public List<FunctionDeclarationResponse> getFunctionDeclarationsByToolId(String toolId) {
        log.info("Fetching function declarations for tool: {}", toolId);

        return functionDeclarationRepository.findByToolId(toolId).stream()
                .map(toolMapper::toFunctionDeclarationResponse)
                .collect(Collectors.toList());
    }

    /**
     * JSON schema validation
     */
    private void validateParametersJson(String parametersJson) {
        try {
            ObjectMapper objectMapper = new ObjectMapper();
            objectMapper.readTree(parametersJson);
        } catch (Exception e) {
            throw new InvalidRequestException("Invalid JSON schema: " + e.getMessage());
        }
    }

    private void validateFunctionDeclarations(List<CreateFunctionDeclarationRequest> declarations) {
        if (declarations != null) {
            declarations.forEach(fd -> validateParametersJson(fd.getParametersJson()));
        }
    }
}