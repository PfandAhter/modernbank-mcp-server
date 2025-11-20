package com.modernbank.mcp_server.api.client;

import com.modernbank.mcp_server.api.request.BaseRequest;
import com.modernbank.mcp_server.api.request.GetAccountDetailsRequest;
import com.modernbank.mcp_server.api.request.GetSavedAccountsRequest;
import com.modernbank.mcp_server.api.response.GetSavedAccountsResponse;
import com.modernbank.mcp_server.api.response.GetAccountDetailsResponse;
import com.modernbank.mcp_server.api.response.GetAccountsResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "account-service", url = "${feign.client.account-service.url}")
public interface AccountServiceClient {

    @PostMapping("${feign.client.account-service.getAccounts}")
    GetAccountsResponse getAccounts(@RequestBody BaseRequest baseRequest);

    @PostMapping("${feign.client.account-service.getAccountDetails}")
    GetAccountDetailsResponse getAccountDetails(@RequestBody GetAccountDetailsRequest request);

    @PostMapping("${feign.client.account-service.getSavedAccounts}")
    GetSavedAccountsResponse getSavedAccounts(@RequestBody GetSavedAccountsRequest request);
}