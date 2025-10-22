package com.modernbank.mcp_server.service.impl;

import com.google.gson.Gson;
import com.modernbank.mcp_server.api.response.BaseResponse;
import com.modernbank.mcp_server.api.response.GetAccountDetailsResponse;
import com.modernbank.mcp_server.api.response.GetAccountsResponse;
import com.modernbank.mcp_server.api.response.GetTransactionsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class ResponseMapper {

    private final Gson gson = new Gson();

    public Map<String, Object> toResultMap(Object execResult) {
        Map<String, Object> result = new HashMap<>();

        if (execResult == null) {
            result.put("type", "text");
            result.put("content", "İşlemden sonuç dönmedi.");
            return result;
        }

        if (execResult instanceof Map) {
            result.putAll((Map<String, Object>) execResult);
            return result;
        }

        if (execResult instanceof BaseResponse) {
            result.put("type", "notification");
            result.put("content", ((BaseResponse) execResult).getProcessMessage());
            result.put("level", "info");
            return result;
        }

        // ✅ Tip bazlı dönüşümler
        if (execResult instanceof GetAccountsResponse response) {
            result.put("type", "account_selection");
            result.put("content", "Hangi hesabınızı kullanmak istersiniz?");
            result.put("data", Map.of("accounts", response.getAccounts()));
            return result;
        }

        if(execResult instanceof GetTransactionsResponse response){
            result.put("type", "transaction_list");
            result.put("content", "İşte son işlemleriniz:");
            result.put("data", Map.of("transactions", response.getTransactions()));
            return result;
        }

        if (execResult instanceof GetAccountDetailsResponse response) {
            result.put("type", "text");
            result.put("content", String.format(
                    "%s hesabınızda %.2f %s bulunmaktadır.",
                    response.getAccount().getName(),
                    response.getAccount().getBalance(),
                    response.getAccount().getCurrency()
            ));
            return result;
        }

        /*if (execResult instanceof TransferMoneyResponse response) {
            result.put("type", "notification");
            result.put("content", response.getProcessMessage());
            result.put("level", "success");
            return result;
        }*/

        // Fallback
        result.put("type", "text");
        result.put("content", gson.toJson(execResult));
        return result;
    }
}
