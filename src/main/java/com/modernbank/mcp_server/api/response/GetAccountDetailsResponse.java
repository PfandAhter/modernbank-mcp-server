package com.modernbank.mcp_server.api.response;

import com.modernbank.mcp_server.api.dto.AccountDTO;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter

public class GetAccountDetailsResponse {
    private AccountDTO account;
}