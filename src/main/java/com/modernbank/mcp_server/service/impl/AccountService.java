package com.modernbank.mcp_server.service.impl;

import com.modernbank.mcp_server.api.client.AccountServiceClient;
import com.modernbank.mcp_server.api.request.BaseRequest;
import com.modernbank.mcp_server.api.request.GetAccountDetailsRequest;
import com.modernbank.mcp_server.api.request.GetSavedAccountsRequest;
import com.modernbank.mcp_server.service.ServiceHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class AccountService implements ServiceHandler {

    private final AccountServiceClient accountClient;

    @Override
    public Object execute(Map<String, Object> parameters) {
        String functionName  = (String) parameters.get("functionName");
        String userId = (String) parameters.get("X-User-Id");
        String userEmail = (String) parameters.get("X-User-Email");


        return switch (functionName) {
            case "get_user_accounts" -> handleGetAccountList(parameters, userId, userEmail);
            case "get_saved_accounts" -> handleGetSavedAccountList(parameters, userId, userEmail);
            case "get_user_account_details" -> handleGetAccountDetails(parameters, userId, userEmail);
            default -> throw new IllegalArgumentException("Unknown function: " + functionName);
        };
    }

    private Object handleGetAccountList(Map<String, Object> parameters, String userId, String userEmail) {
        // İşlem listesini alma işlemleri
        BaseRequest baseRequest = BaseRequest.builder()
                .userEmail(userEmail)
                .userId(userId)
                .build();
        try{
            return accountClient.getAccounts(baseRequest);
        }catch (Exception e) {
            throw new RuntimeException("Account service Get Account List error: " + e.getMessage(), e);
        }
    }

    private Object handleGetSavedAccountList(Map<String, Object> parameters, String userId, String userEmail) {
        // İşlem listesini alma işlemleri
        GetSavedAccountsRequest request = new GetSavedAccountsRequest();
        request.setQuery((String) parameters.getOrDefault("query", ""));
        request.setUserId(userId);
        request.setUserEmail(userEmail);

        try{
            return accountClient.getSavedAccounts(request);
        }catch (Exception e) {
            throw new RuntimeException("Account service Get Account List error: " + e.getMessage(), e);
        }
    }

    private Object handleGetAccountDetails(Map<String, Object> parameters, String userId, String userEmail) {
        // Belirli bir işlemin detaylarını alma işlemleri
        String accountId = (String) parameters.get("accountId");

        GetAccountDetailsRequest request = new GetAccountDetailsRequest();
        request.setAccountId(accountId);
        request.setUserEmail(userEmail);
        request.setUserId(userId);

        try{
            return accountClient.getAccountDetails(request);
        }catch (Exception e){
            throw new RuntimeException("Account service Get Account Details error: " + e.getMessage(), e);
        }
    }
}