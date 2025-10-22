package com.modernbank.mcp_server.api.response;

import com.modernbank.mcp_server.model.Message;
import com.modernbank.mcp_server.model.PendingRequest;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class McpResponse {
    private List<Message> messages;
    private PendingRequest pendingRequest; // (örneğin hesap seçimi gerektiğinde)
}