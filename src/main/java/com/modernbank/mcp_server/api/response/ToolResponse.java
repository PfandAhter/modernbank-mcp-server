package com.modernbank.mcp_server.api.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ToolResponse {
    private String id;
    private String name;
    private String description;
    private boolean enabled;
    private List<FunctionDeclarationResponse> functionDeclarations;
    private Instant createdAt;
    private Instant updatedAt;
}
