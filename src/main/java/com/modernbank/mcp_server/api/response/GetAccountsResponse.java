package com.modernbank.mcp_server.api.response;

import com.modernbank.mcp_server.api.dto.AccountDTO;
import lombok.*;

import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class GetAccountsResponse{
    private List<AccountDTO> accounts;
    private String firstName;
    private String secondName;
    private String lastName;
}
