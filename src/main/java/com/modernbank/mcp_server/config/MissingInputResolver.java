package com.modernbank.mcp_server.config;

import com.google.genai.Client;
import com.google.genai.types.*;
import com.google.gson.Gson;
import com.modernbank.mcp_server.api.client.AccountServiceClient;
import com.modernbank.mcp_server.api.request.BaseRequest;
import com.modernbank.mcp_server.api.request.SendMessageRequest;
import com.modernbank.mcp_server.service.ServiceHandler;
import com.modernbank.mcp_server.service.impl.ResponseMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;

@Component
@RequiredArgsConstructor
public class MissingInputResolver {

    private final AccountServiceClient accountServiceClient;
    private final Client geminiClient; // ✅ AI analiz için ekledik
    private final Gson gson;
    private final ResponseMapper responseMapper;
    private final ServiceRegistry serviceRegistry;

    public Optional<Map<String, Object>> resolve(String functionName, Map<String, Object> params, SendMessageRequest req) {

        // 🔹 1️⃣ Eksik accountId kontrolü (mevcut hali)
        if (functionName.equals("transaction_list") && isMissing(params, "accountId")) {
            var accounts = accountServiceClient.getAccounts(
                    BaseRequest.builder()
                            .userId(req.getUserId())
                            .userEmail(req.getUserEmail())
                            .userRole(req.getUserRole())
                            .build()
            );

            Map<String, Object> getUserAccountsParam = new HashMap<>();
            getUserAccountsParam.put("functionName", "get_user_accounts");
            getUserAccountsParam.put("X-User-Id", params.get("X-User-Id"));
            getUserAccountsParam.put("X-User-Email", params.get("X-User-Email"));
            getUserAccountsParam.put("X-User-Role", params.get("X-User-Role"));

            ServiceHandler service = serviceRegistry.getService("get_user_accounts");
            Object execResult = service.execute(getUserAccountsParam);
            Map<String, Object> result = responseMapper.toResultMap(execResult);

            List<Map<String, Object>> options = accounts.getAccounts()
                    .stream()
                    .map(a -> Map.<String, Object>of("id", a.getId(), "name", a.getName()))
                    .toList();

            return Optional.of(Map.of(
                    "options", options,
                    "message", Map.of(
                            "id", UUID.randomUUID().toString(),
                            "role", "assistant",
                            "type", result.getOrDefault("type","account_selection"),
                            "content", "Lütfen işlem yapmak istediğiniz hesabı seçin:",
                            "data", result.get("data")),
                            "timestamp", Instant.now().toString()
                    )
            );
        }

        // HICBIRSEY YOK ISE GIRECEK.
        if (functionName.equals("get_saved_accounts") && (!params.containsKey("amount") && !params.containsKey("query") && !params.containsKey("description"))) {
            ServiceHandler service = serviceRegistry.getService("get_saved_accounts");
            Object execResult = service.execute(params);

            return Optional.of(Map.of(
                    "options", List.of(),
                    "message", Map.of(
                            "id", UUID.randomUUID().toString(),
                            "role", "assistant",
                            "type", "saved_account_selection",
                            "content", "Kayıtlı kullanıcılarınız arasından seçim yapabilirsiniz, İşlem yapmak için sorgu giriniz.:",
                            "data", execResult,
                            "timestamp", Instant.now().toString()
                    )
            ));
        }

        // 🔹 2️⃣ CONFIRM_TRANSFER onayı eksikse veya belirsizse AI ile analiz et
        if (functionName.equals("transfer_money")) {
            String lastUserMessage = req.getMessages()
                    .get(req.getMessages().size() - 1)
                    .getContent()
                    .trim();

            // AI'ya minik bir prompt gönderelim:
            String prompt = """
                    Determine whether the following user message expresses CONFIRMATION or REJECTION
                    regarding a pending money transfer.
                    Respond strictly as one word: either "CONFIRM" or "REJECT".
                    IF USER MESSAGE DOES NOT CLEARLY INDICATE CONFIRM DO NOT RETURN "CONFIRM".
                    IF USER MESSAGE DOES NOT CLEARLY INDICATE REJECT DO NOT RETURN "REJECT".
                    Message: "%s"
                    """.formatted(lastUserMessage);

            GenerateContentConfig config = GenerateContentConfig.builder()
                    .systemInstruction(Content.fromParts(Part.fromText("You are a classifier.")))
                    .thinkingConfig(ThinkingConfig.builder().thinkingBudget(0).build())
                    .build();

            GenerateContentResponse aiResponse = geminiClient.models.generateContent(
                    "gemini-flash-latest",
                    List.of(Content.fromParts(Part.fromText(prompt))),
                    config
            );


            String decision = "";

            // Prefer direct text if available
            if (aiResponse.text() != null && !aiResponse.text().isBlank()) {
                decision = aiResponse.text().trim().toUpperCase();
            } else if (aiResponse.candidates().isPresent() && !aiResponse.candidates().get().isEmpty()) {
                var firstCandidate = aiResponse.candidates().get().get(0);
                // Safely obtain a string representation without calling nested accessors that may not exist
                try {
                    decision = firstCandidate.toString().trim().toUpperCase();
                } catch (Exception e) {
                    decision = gson.toJson(firstCandidate).trim().toUpperCase();
                }
            }

            if (decision.contains("CONFIRM")) {
                // ✅ Kullanıcı onayladı → transfer işlemi devam edebilir
                return Optional.of(Map.of(
                        "options", List.of(Map.of("intent", "CONFIRM"))
                ));
            } else if (decision.contains("REJECT")) {
                // 🚫 Kullanıcı iptal etti
                return Optional.of(Map.of(
                        "options", List.of(Map.of("intent", "REJECT")),
                        "message", Map.of(
                                "id", UUID.randomUUID().toString(),
                                "role", "assistant",
                                "type", "text",
                                "content", "🚫 İşlem iptal edildi.",
                                "timestamp", Instant.now().toString()
                        )
                ));
            } else {
                // ❓ Anlamadık, kullanıcıya tekrar soralım
                return Optional.of(Map.of(
                        "message", Map.of(
                                "id", UUID.randomUUID().toString(),
                                "role", "assistant",
                                "type", "text",
                                "content", "Ne yazık ki yanıtınızı anlayamadım. Lütfen sadece 'evet' veya 'hayır' olarak cevap verin.",
                                "timestamp", Instant.now().toString()
                        )
                ));
            }
        }

        return Optional.empty();
    }

    private boolean isMissing(Map<String, Object> params, String key) {
        return !params.containsKey(key) || params.get(key) == null || params.get(key).toString().isBlank();
    }
}