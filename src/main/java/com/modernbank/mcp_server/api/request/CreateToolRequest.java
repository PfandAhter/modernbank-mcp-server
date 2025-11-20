package com.modernbank.mcp_server.api.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateToolRequest {
    @NotBlank(message = "Tool name is required")
    private String name;

    private String description;

    @Builder.Default
    private boolean enabled = true;

    @Valid
    private List<CreateFunctionDeclarationRequest> functionDeclarations;
}