package com.modernbank.mcp_server.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PendingRequest {
    private String function;
    private List<Map<String, Object>> options; // kullanıcıya gösterilecek seçimler
    private Map<String, Object> arguments;
}
