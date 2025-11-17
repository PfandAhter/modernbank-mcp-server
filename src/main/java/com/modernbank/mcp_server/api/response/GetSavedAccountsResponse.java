package com.modernbank.mcp_server.api.response;

import com.modernbank.mcp_server.api.dto.SavedAccountDTO;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class GetSavedAccountsResponse {
    private List<SavedAccountDTO> savedAccounts;
}