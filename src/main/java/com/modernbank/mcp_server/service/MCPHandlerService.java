package com.modernbank.mcp_server.service;

import com.modernbank.mcp_server.api.request.SendMessageRequest;

public interface MCPHandlerService {
    Object processRequest(SendMessageRequest request);
}