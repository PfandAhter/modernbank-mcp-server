package com.modernbank.mcp_server.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ChatMessage {
    private String role;     // "user" | "assistant" | "system"
    private String content;  // mesaj içeriği
    private LocalDateTime time;
}