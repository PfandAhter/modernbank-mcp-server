package com.modernbank.mcp_server.api.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FunctionDeclarationResponse {
    private UUID id;
    private String name;
    private String description;
    private String parametersJson;
    private List<String> requiredFields;
    private Instant createdAt;
    private Instant updatedAt;
}