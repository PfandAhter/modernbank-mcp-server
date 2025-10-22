package com.modernbank.mcp_server.api.request;

import lombok.*;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class GetAllTransactionsRequest extends BaseRequest{
    private String accountId;
    private int page;
    private int size;

    private String type;
    private String dateRange;
}