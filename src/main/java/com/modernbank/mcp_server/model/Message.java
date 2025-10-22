package com.modernbank.mcp_server.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class Message {
    private String id;
    private String role; // "assistant" | "user"
    private String type; // "text" | "notification" | "account_selection" | "transaction_list" | ...
    private String content;
    private Object data; // account list, transactions, vs.
    private String timestamp;
}
