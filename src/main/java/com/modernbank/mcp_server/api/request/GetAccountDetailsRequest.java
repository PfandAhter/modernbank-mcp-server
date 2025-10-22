package com.modernbank.mcp_server.api.request;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class GetAccountDetailsRequest extends BaseRequest{
    private String accountId;
}