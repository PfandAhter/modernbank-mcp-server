package com.modernbank.mcp_server.api.client;

import com.modernbank.mcp_server.api.request.GetAllTransactionsRequest;
import com.modernbank.mcp_server.api.request.TransferMoneyBetweenUsersRequest;
import com.modernbank.mcp_server.api.response.BaseResponse;
import com.modernbank.mcp_server.api.response.GetTransactionsResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;


@FeignClient(name = "transaction-service", url = "${feign.client.transaction-service.url}")
public interface TransactionServiceClient {

    @GetMapping("${feign.client.transaction-service.getTransactions}")
    GetTransactionsResponse getTransactions(@RequestBody GetAllTransactionsRequest request);

    @PostMapping("${feign.client.transaction-service.transferMoney}")
    BaseResponse transferMoneyBetweenAccounts(@RequestBody TransferMoneyBetweenUsersRequest request);
}