package com.modernbank.mcp_server.api.request;

import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateToolRequest {
    private String name;
    private String description;
    private Boolean enabled;

    @Valid
    private List<CreateFunctionDeclarationRequest> functionDeclarations;
}
