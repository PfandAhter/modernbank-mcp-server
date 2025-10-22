package com.modernbank.mcp_server.service;

import java.util.Map;

public interface ServiceHandler {
    Object execute(Map<String, Object> parameters);
}
