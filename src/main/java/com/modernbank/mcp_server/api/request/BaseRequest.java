package com.modernbank.mcp_server.api.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.*;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder

public class BaseRequest {

    @JsonIgnore
    private LocalDateTime time = LocalDateTime.now();

    @JsonIgnore
    private String token;

    private String userId;

    private String userRole;

    private String userEmail;
}