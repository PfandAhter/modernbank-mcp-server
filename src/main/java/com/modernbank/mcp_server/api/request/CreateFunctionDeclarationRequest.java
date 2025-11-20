package com.modernbank.mcp_server.api.request;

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
public class CreateFunctionDeclarationRequest {
    @NotBlank(message = "Function name is required")
    private String name;

    @NotBlank(message = "Description is required")
    private String description;

    @NotBlank(message = "Parameters JSON is required")
    private String parametersJson;

    private List<String> requiredFields;
}
