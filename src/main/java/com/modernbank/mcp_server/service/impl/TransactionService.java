package com.modernbank.mcp_server.service.impl;

import com.modernbank.mcp_server.api.client.TransactionServiceClient;
import com.modernbank.mcp_server.api.request.GetAllTransactionsRequest;
import com.modernbank.mcp_server.api.request.TransferMoneyRequest;
import com.modernbank.mcp_server.service.ServiceHandler;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class TransactionService implements ServiceHandler {

    private final TransactionServiceClient transactionClient;

    @Override
    public Object execute(Map<String, Object> parameters) {
        String functionName = (String) parameters.get("functionName");
        String userId = (String) parameters.get("X-User-Id");
        String userEmail = (String) parameters.get("X-User-Email");

        return switch (functionName) {
            case "transaction_list" -> handleTransactionList(parameters, userId, userEmail);
            case "transfer_money" -> handleTransactionCreate(parameters, userId, userEmail);
            //case "transaction_create" -> handleTransactionCreate(parameters, userId, userEmail);
            case "ATM_transaction_create" -> handleATMTransaction(parameters, userId, userEmail);
            default -> throw new IllegalArgumentException("Unknown function: " + functionName);
        };
    }

    private Object handleTransactionList(Map<String, Object> parameters, String userId, String userEmail) {
        Integer limit = parameters.get("size") != null
                ? ((Number) parameters.get("size")).intValue()
                : 5;

        String accountId = (String) parameters.get("accountId");

        try {
            GetAllTransactionsRequest request = new GetAllTransactionsRequest();

            request.setSize(limit);
            request.setPage(0);
            request.setAccountId(accountId);
            request.setType("ALL");
            request.setDateRange("MONTH");
            request.setUserEmail(userId);
            request.setUserEmail(userEmail);

            return transactionClient.getTransactions(
                    request
            );
        } catch (FeignException e) {
            throw new RuntimeException("Transaction service Transaction List error: " + e.getMessage(), e);
        }
    }

    private Object handleTransactionCreate(Map<String, Object> parameters, String userId, String userEmail) {
        // Burada yeni işlem oluşturma mantığı
        /*Map<String, Object> body = Map.of(
                "userId", userId,
                "amount", parameters.getOrDefault("amount", 0),
                "type", parameters.getOrDefault("type", "EXPENSE"),
                "description", parameters.getOrDefault("description", "Manual transaction")
        );*/

        TransferMoneyRequest request = new TransferMoneyRequest();

        request.setFromIBAN((String)parameters.getOrDefault("fromIBAN",""));
        request.setToIBAN((String)parameters.getOrDefault("toIBAN",""));
        request.setAmount((Integer)parameters.getOrDefault("amount",0));
        request.setDescription((String)parameters.getOrDefault("description","Automatic transaction"));
        request.setToFirstName((String)parameters.getOrDefault("toFirstName",""));
        request.setToSecondName((String)parameters.getOrDefault("toSecondName",""));
        request.setToLastName((String)parameters.getOrDefault("toLastName",""));
        request.setByAi("TRUE");
        request.setUserEmail(userEmail);
        request.setUserId(userId);

        try {
            return transactionClient.transferMoneyBetweenAccounts(request);
        } catch (FeignException e) {
            throw new RuntimeException("Transaction service Transaction Create error: " + e.getMessage(), e);
        }
    }

    private Object handleATMTransaction(Map<String, Object> parameters, String userId, String userEmail) {
        // ATM işlemleri için ayrı endpoint veya mantık
        String atmId = (String) parameters.getOrDefault("atmId", "ATM-001");
        Double amount = ((Number) parameters.getOrDefault("amount", 0)).doubleValue();

        try {
            return null;
//            return transactionClient.performATMTransaction("Bearer " + jwt, atmId, userId, amount);
        } catch (FeignException e) {
            throw new RuntimeException("ATM transaction error: " + e.getMessage(), e);
        }
    }
}