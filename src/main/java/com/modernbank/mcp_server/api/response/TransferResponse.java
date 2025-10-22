package com.modernbank.mcp_server.api.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class TransferResponse {
    private boolean success;
    private String transactionId;
    private String message;
    private double newBalance;
}
