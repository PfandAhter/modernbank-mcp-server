package com.modernbank.mcp_server.config;

import com.modernbank.mcp_server.api.client.AccountServiceClient;
import com.modernbank.mcp_server.api.request.BaseRequest;
import com.modernbank.mcp_server.api.request.SendMessageRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class MissingInputResolver {

    private final AccountServiceClient accountServiceClient;

    public Optional<Map<String, Object>> resolve(String functionName, Map<String, Object> params, SendMessageRequest req) {

        if (functionName.equals("transaction_list") && isMissing(params, "accountId")) {
            var accounts = accountServiceClient.getAccounts(
                    BaseRequest.builder()
                            .userId(req.getUserId())
                            .userEmail(req.getUserEmail())
                            .userRole(req.getUserRole())
                            .build()
            );

            List<Map<String, Object>> options = accounts.getAccounts()
                    .stream()
                    .map(a -> Map.<String, Object>of("id", a.getId(), "name", a.getName()))
                    .toList();

            return Optional.of(Map.of(
                    "options", options, // ✅ MCPHandlerServiceImpl burayı bekliyor
                    "message", Map.of(
                            "id", UUID.randomUUID().toString(),
                            "role", "assistant",
                            "type", "account_selection", // ✅ frontend kartlı gösterim için gerekli
                            "content", "Lütfen işlem yapmak istediğiniz hesabı seçin:",
                            "data", Map.of("accounts", options),
                            "timestamp", Instant.now().toString()
                    )
            ));
        }

        return Optional.empty();
    }

    private boolean isMissing(Map<String, Object> params, String key) {
        return !params.containsKey(key) || params.get(key) == null || params.get(key).toString().isBlank();
    }
}