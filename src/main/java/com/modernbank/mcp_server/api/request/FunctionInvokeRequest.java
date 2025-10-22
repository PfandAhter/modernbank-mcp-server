package com.modernbank.mcp_server.api.request;

import lombok.*;

import java.util.Map;

@Getter
@Setter
public class FunctionInvokeRequest extends BaseRequest{
    private String functionName;
    private Map<String, Object> arguments;
}