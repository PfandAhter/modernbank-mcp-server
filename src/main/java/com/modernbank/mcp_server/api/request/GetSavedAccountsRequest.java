package com.modernbank.mcp_server.api.request;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class GetSavedAccountsRequest extends BaseRequest{
    private String query;
}