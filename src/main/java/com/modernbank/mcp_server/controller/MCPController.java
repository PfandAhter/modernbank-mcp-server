package com.modernbank.mcp_server.controller;

import com.modernbank.mcp_server.api.MCPControllerApi;
import com.modernbank.mcp_server.api.request.FunctionInvokeRequest;
import com.modernbank.mcp_server.api.request.SendMessageRequest;
import com.modernbank.mcp_server.service.MCPHandlerService;
import com.modernbank.mcp_server.service.impl.MCPHandlerServiceImpl;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/v1/api/mcp")
@RequiredArgsConstructor
public class MCPController implements MCPControllerApi {

    private final MCPHandlerService mcpHandlerService;

    @PostMapping("/process-old")
    public ResponseEntity<?> processMessage(
            //@RequestHeader("Authorization") String authorization,
            @RequestBody MessageRequest request
    ) {
        /*try {
            // Bearer prefix'ini kaldır
//            String jwt = authorization.replace("Bearer ", "");
            String jwt = "test ";

            Object result = mcpHandler.processRequest(request.getMessage(), jwt);
            return ResponseEntity.ok(result);

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }*/
        return null;
    }

    @Override
    public ResponseEntity<?> processMessage(SendMessageRequest request) {
        try{
            Object result = mcpHandlerService.processRequest(request);

            return ResponseEntity.ok(result);
        }catch (Exception e){
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    @Override
    public ResponseEntity<?> invoke(FunctionInvokeRequest request) {
        return null;
    }

    @Data
    static class MessageRequest {
        private String message;
    }
}