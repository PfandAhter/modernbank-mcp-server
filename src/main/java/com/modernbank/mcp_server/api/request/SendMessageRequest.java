package com.modernbank.mcp_server.api.request;

import com.modernbank.mcp_server.model.ChatMessage;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Getter
@Setter
public class SendMessageRequest extends BaseRequest{
    private List<ChatMessage> messages = new ArrayList<>();
    private Map<String, Object> arguments;
}