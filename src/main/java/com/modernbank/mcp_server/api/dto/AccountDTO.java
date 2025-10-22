package com.modernbank.mcp_server.api.dto;

import com.modernbank.mcp_server.model.enums.Currency;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter

public class AccountDTO {

    private String id;

    private String iban;

    private String name;

    private double balance;

    private Currency currency;
}