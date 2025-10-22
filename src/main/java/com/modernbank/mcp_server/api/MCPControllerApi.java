package com.modernbank.mcp_server.api;

import com.modernbank.mcp_server.api.request.FunctionInvokeRequest;
import com.modernbank.mcp_server.api.request.SendMessageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

public interface MCPControllerApi {

    @PostMapping(path = "/process")
    ResponseEntity<?> processMessage(@RequestBody SendMessageRequest request);

    @PostMapping(path = "/invoke")
    ResponseEntity<?> invoke(@RequestBody FunctionInvokeRequest request);
}