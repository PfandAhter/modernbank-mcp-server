package com.modernbank.mcp_server.api.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class TransferRequest {
    private String fromAccount;
    private String toAccount;
    private double amount;
    private String description;
}
