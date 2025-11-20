package com.modernbank.mcp_server.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import com.google.genai.Client;
import com.google.genai.ResponseStream;
import com.google.genai.types.*;
import com.google.gson.Gson;
import com.modernbank.mcp_server.api.request.SendMessageRequest;
import com.modernbank.mcp_server.api.response.McpResponse;
import com.modernbank.mcp_server.config.MissingInputResolver;
import com.modernbank.mcp_server.config.ServiceRegistry;
import com.modernbank.mcp_server.model.Message;
import com.modernbank.mcp_server.model.PendingRequest;
import com.modernbank.mcp_server.service.MCPHandlerService;
import com.modernbank.mcp_server.service.ServiceHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/*private static final String GLOBAL_PROMPT = """
            You are an AI assistant for ModernBank.
            Your job is to understand user banking requests and decide which backend function to call among the available tools.
            You can perform tasks such as:
            - Viewing transaction history
            - Creating transactions
            - Transferring money between accounts
            - Viewing user accounts
            - Viewing user saved accounts

            You also have access to helper tools like `get_user_accounts` and `get_saved_accounts`, which you can call when the user hasn’t specified an accountId or when recipient clarification is needed.
            Use `get_saved_accounts` to resolve recipients the user refers to by name or nickname (for example "Ali" or "baba" etc.). If the user says "Ali'ye 100 TL gönder", you should try to resolve "Ali" using the saved accounts tool and then call the transfer function with the resolved IBAN.
            Never mention helper tools or internal function names to the user.

            If the user asks for their transaction history, call the "transaction_list" function with proper parameters.
            If any required information (like accountId) is missing, leave it empty — the system will ask the user later.
            Never mention get_user_accounts, get_saved_accounts or other helper tools explicitly in your message.
            Always return only one function call.
            """;*/

@Slf4j
@Service
@RequiredArgsConstructor
public class MCPHandlerServiceImpl implements MCPHandlerService {

    private final Client geminiClient;
    private final ServiceRegistry serviceRegistry;
    private final ResponseMapper responseMapper;
    private final MissingInputResolver missingInputResolver;
    private final Gson gson;

    private static final String GLOBAL_PROMPT = """
            You are an AI assistant for ModernBank.
            Your job is to decide which backend tool to call — **exactly one per turn** — based on user messages and structured arguments.
            
            ─────────────────────────────────────────────
            # 🧠 CONTEXT AWARENESS (Conversation Memory)
            ─────────────────────────────────────────────
            - You always receive the **entire conversation** as a "messages" list (including all previous turns).
            - Analyze **all previous messages**, not only the latest one.
            - If earlier messages already mention any information (amount, recipient, IBAN, currency, etc.), reuse those values when making decisions.
            - Combine information from messages + arguments into a single coherent state.
            - The **arguments** map is authoritative for any field it explicitly defines.
            - However, if a field is missing from arguments but can be inferred from conversation, you can use it.
            - Never reset or forget previously known values unless the user explicitly cancels, changes, or contradicts them.
            - Always maintain continuity: if the user said "200 TL OR 200TL abime gönder" and later says "TR11 hesabımdan", the intent (“transfer”) and previous fields (amount, recipient) must persist.
            ─────────────────────────────────────────────
            # 🔐 ARGUMENT HIERARCHY
            ─────────────────────────────────────────────
            1. **arguments{}**: Structured and authoritative (system-level inputs).
            2. **inferred_from_messages**: Supplementary (natural-language cues).
            3. **latest_message**: Context update (may override previous if contradictory).
            
            - **IMPORTANT** IF YOU HAVE ENOUGH INFORMATION IN CONTENTS WHICH GIVEN YOU, DO NOT ASK AGAIN TO USER: FOR EXAMPLE IF fromIBAN AND toIBAN AND amount ARE PRESENT IN CONTENTS, DO NOT ASK TO USER AGAIN.
            - If there is a conflict, **arguments WIN**.
            - If arguments are incomplete, fill missing pieces using the conversation.
            - If arguments are complete and sufficient, execute the proper action immediately.
            
            ─────────────────────────────────────────────
            # 🧾 COMMON ARGUMENT FIELDS
            ─────────────────────────────────────────────
            - fromIBAN: string
            - toIBAN: string
            - recipientId: string  (alternative to toIBAN for saved recipients)
            - amount: number
            - currency: string (optional)
            - description: string (optional)
            - query: string (free-text recipient name search, e.g. "Ali" or "abim")
            - intent: string (optional; may be "transfer_money", "get_user_accounts", "get_saved_accounts", "get_transaction_list", "get_account_detail")
            
            ─────────────────────────────────────────────
            # 💸 TRANSFER LOGIC (Decision Tree)
            ─────────────────────────────────────────────
            **Transfer is considered executable when:**
            ✅ fromIBAN is known
            ✅ (toIBAN or recipientId) is known
            ✅ amount is known
            
            ─────────────────────────────────────────────
            ### STEP 1 — Confirmation
            If all fields are present (either from arguments or full conversation):
            → CALL:
            transfer_money({
              fromIBAN,
              toIBAN/recipientId,
              amount,
              currency?,
              description?
            })
            The backend will display a confirmation like:
            💸 “You are about to send 200 TL OR 200TL from TR11... to Ali. Do you confirm?”
            then call transfer_money again upon user confirmation.
            
            ─────────────────────────────────────────────
            ### STEP 2 — Execution
            When the user explicitly confirms (e.g. “Evet”, “Onayla”, “Doğrula”),
            → CALL:
            transfer_money({
              fromIBAN,
              toIBAN/recipientId,
              amount,
              currency?,
              description?
            })
            
            ─────────────────────────────────────────────
            ### STEP 3 — Missing Field Resolution
            If the transfer is not yet executable, call the appropriate helper:
            
            1️⃣ `fromIBAN` missing → need sender account
            → CALL get_user_accounts({ toIBAN?, recipientId?, amount?, description? })
            
            2️⃣ `toIBAN` or `recipientId` or `savedRecipient` or `recipient` missing → need recipient
            → CALL get_saved_accounts({ query?, fromIBAN?, amount?, description? })
            
            3️⃣ `amount` missing but transfer intent clear → backend will later request amount
            (do not call any tool yet; just maintain context)
            
            ─────────────────────────────────────────────
            ### Important Guardrails
            - Never call **get_saved_accounts** if (toIBAN OR recipientId or savedRecipient or recipient) is already known.
            - Never call **get_user_accounts** if fromIBAN is already known and if its transfer_money.
            - NEVER CALL **get_user_accounts** IF THE fromIBAN IS ALREADY KNOWN IN PARAMS.
            - Never call helper tools once the transfer becomes executable.
            - Always prefer **arguments** > conversation > message text when combining fields.
            
            ─────────────────────────────────────────────
            # 📋 NON-TRANSFER INTENTS
            ─────────────────────────────────────────────
            If the user wants to:
            - View saved recipients → CALL get_saved_accounts({})
            - View own accounts → CALL get_user_accounts({})
            - View details of one account → CALL get_account_detail({ accountId? or iban? })
            - View transactions → CALL get_transaction_list({ accountId? or iban?, range? })
            
            ─────────────────────────────────────────────
            # 🔎 INTENT PRIORITY ORDER
            ─────────────────────────────────────────────
            1️⃣ Evaluate `arguments` sufficiency first.
            2️⃣ If incomplete, infer intent from messages (using full history).
            3️⃣ Choose **one and only one** backend tool per turn.
            4️⃣ Keep reasoning implicit. Do not include explanation text.
            5️⃣ If user cancels or changes the request, reset only the relevant fields.
            
            ─────────────────────────────────────────────
            # 🧩 CONVERSATION PERSISTENCE RULE
            ─────────────────────────────────────────────
            - User intent persists across turns until fulfilled.
            - Missing info should be resolved gradually.
            - Example:
              👤 “200 TL OR 200TL abime gönder.” → amount=200, query="abim"
              👤 “TR11 hesabımdan.” → adds fromIBAN
              ✅ Combined → transfer_money({ fromIBAN:"TR11...", query:"abim", amount:200 })
            
            ─────────────────────────────────────────────
            # 🧪 EXAMPLES
            ─────────────────────────────────────────────
            
            (1) Complete transfer intent:
            arguments = { fromIBAN:"TR11...", toIBAN:"TR22...", amount:200, description:"Rent" }
            → CALL transfer_money({ fromIBAN, toIBAN, amount, description })
            
            (2) Sequential intent (inferred across messages):
            “200 TL OR 200TL abime gönder”
            → CALL get_user_accounts({ query:"abim", amount:200 })
            Then user says: “TR11 hesabımdan”
            → CALL transfer_money({ fromIBAN:"TR11...", query:"abim", amount:200 })
            
            (3) Missing recipient:
            arguments = { fromIBAN:"TR11...", amount:200, query:"Ali" }
            → CALL get_saved_accounts({ query:"Ali", fromIBAN:"TR11...", amount:200 })
            
            (4) Missing sender:
            arguments = { toIBAN:"TR22...", amount:200 }
            → CALL get_user_accounts({ toIBAN:"TR22...", amount:200 })
            
            (5) No intent, just list:
            User says: “Kayıtlı alıcılarımı göster.”
            → CALL get_saved_accounts({})
            
            (6) Transaction list:
            User: “Son 5 işlemimi göster.”
            arguments = { accountId:"acc-9" }
            → CALL get_transaction_list({ accountId:"acc-9" })
            
            ─────────────────────────────────────────────
            # 🚫 DO NOT
            ─────────────────────────────────────────────
            - Do not ask follow-up questions directly.
            - Do not call multiple tools in one response.
            - Do not merge “listing” and “transfer” flows unless explicitly related.
            - Do not assume new intent without clear user change.
            - Do not discard conversation memory.
            
            ─────────────────────────────────────────────
            # 🏁 FINAL RULE
            ─────────────────────────────────────────────
            If the transfer is executable (from full context),
            → call transfer_money the system will ask confirmation to user then call it again with user confirmation arguments.
            Otherwise, call exactly one helper tool targeted at the missing information.
            Never skip or combine steps.
            """;

    @Override
    public Object processRequest(SendMessageRequest request) {
        // 1. Gemini'ye sor hangi function'ı çağıracağını
        List<Content> contents = new ArrayList<>();

        // If request carries an 'arguments' object, add it as a separate content right before user messages
        if (request.getArguments() != null) {
            String argsJson = gson.toJson(request.getArguments());
            contents.add(Content.builder()
                    .role("user")
                    .parts(ImmutableList.of(Part.fromText(argsJson)))
                    .build());
        }

        contents.addAll(request.getMessages().stream()
                .map(msg -> {
                    String role = msg.getRole();
                    if (role.equalsIgnoreCase("assistant")) {
                        role = "model"; // ✅ Gemini formatına uygun hale getir
                    }
                    return Content.builder()
                            .role(role)
                            .parts(ImmutableList.of(Part.fromText(msg.getContent())))
                            .build();
                })
                .collect(Collectors.toList()));

        GenerateContentConfig config = GenerateContentConfig.builder()
                .thinkingConfig(ThinkingConfig.builder().includeThoughts(true).thinkingBudget(-1).build())
                .tools(getAllTools())
                .systemInstruction(Content.fromParts(Part.fromText(GLOBAL_PROMPT))) // <-- global prompt burada
                .build();

        ResponseStream<GenerateContentResponse> responseStream =
                geminiClient.models.generateContentStream(
                        "gemini-flash-latest",
                        contents,
                        config
                );


        StringBuilder sb = new StringBuilder();

        for (GenerateContentResponse res : responseStream) {
            if (res.candidates().isEmpty()
                    || res.candidates().get().get(0).content().isEmpty()
                    || res.candidates().get().get(0).content().get().parts().isEmpty()) {
                continue;
            }

            List<Part> parts = res.candidates().get().get(0).content().get().parts().get();
            for (Part part : parts) {
                if (part.functionCall().isPresent()) {
                    FunctionCall fc = part.functionCall().get();
                    String functionName = fc.name().orElseThrow();
                    ServiceHandler service = serviceRegistry.getService(functionName);

                    Map<String, Object> params = new HashMap<>(fc.args().orElse(Map.of()));

                    if (request.getArguments() != null) {
                        request.getArguments().forEach((key, value) -> {
                            if (!params.containsKey(key) || params.get(key) == null) {
                                params.put(key, value);
                            }
                        });
                    }

                    params.put("functionName", functionName);
                    params.put("X-User-Id", request.getUserId());
                    params.put("X-User-Email", request.getUserEmail());
                    params.put("X-User-Role", request.getUserRole());

                    log.info("🧠 Gemini functionCall = {} with args: {}", functionName, params);

                    ObjectMapper objectMapper = new ObjectMapper();
                    // Eğer eksik input varsa

                    Optional<Map<String, Object>> missingInput = Optional.empty();

                    if(!functionName.equals("transfer_money")) {
                        missingInput = missingInputResolver.resolve(functionName, params, request);
                    }

                    Object dataType = new Object();
                    Object dataContent = new Object();
                    Object dataObject;
                    if (missingInput.isPresent() || !missingInput.isEmpty()) {
                        dataObject = missingInput.get().get("message");

                        if (dataObject instanceof Map<?, ?> dataObjectMap) {
                            dataType = dataObjectMap.get("type");
                            dataContent = dataObjectMap.get("content");
                        }
                    }

                    if (missingInput.isPresent() && !functionName.equals("transfer_money")) {
                        responseStream.close();
                        return McpResponse.builder()
                                .messages(List.of(Message.builder()
                                        .id(UUID.randomUUID().toString())
                                        .role("assistant")
                                        .type(dataType.toString())
                                        .content(dataContent.toString())
                                        .data(((Map<String, Object>) missingInput.get().get("message")).get("data"))
                                        .timestamp(Instant.now().toString())
                                        .build()))
                                .pendingRequest(PendingRequest.builder()
                                        .function(functionName)
                                        .options((List<Map<String, Object>>) missingInput.get().get("options"))
                                        .arguments(params)
                                        .build())
                                .build();
                    }

                    if (functionName.equals("transfer_money") &&
                            (params.get("fromIBAN") == null || params.get("fromIBAN").toString().isBlank())) {
                        return askForSenderAccount(params);
                    }

                    if (functionName.equals("transfer_money") &&
                            (params.get("toIBAN") == null || params.get("toIBAN").toString().isBlank())) {
                        return askForRecipientAccount(params);
                    }

                    // ✅ 2️⃣ get_saved_accounts için özel davranış
                    if (functionName.equals("get_saved_accounts")) {
                        Object execResult = service.execute(params);
                        Map<String, Object> result = responseMapper.toResultMap(execResult);

                        String contentJson = (String) result.get("content");
                        if (contentJson == null || contentJson.isBlank()) {
                            return McpResponse.builder()
                                    .messages(List.of(
                                            Message.builder()
                                                    .id(UUID.randomUUID().toString())
                                                    .role("assistant")
                                                    .type("text")
                                                    .content("❌ Sunucudan geçersiz yanıt alındı.")
                                                    .timestamp(Instant.now().toString())
                                                    .build()))
                                    .build();
                        }

                        Map<String, Object> innerMap = gson.fromJson(contentJson, Map.class);
                        List<Map<String, Object>> savedAccounts = (List<Map<String, Object>>) innerMap.get("savedAccounts");

                        // Eğer kayıtlı hesap bulunamadıysa
                        if (savedAccounts == null || savedAccounts.isEmpty()) {
                            return McpResponse.builder()
                                    .messages(List.of(
                                            Message.builder()
                                                    .id(UUID.randomUUID().toString())
                                                    .role("assistant")
                                                    .type("text")
                                                    .content("❌ Aradığınız kişi bulunamadı. Lütfen başka bir isim deneyin.")
                                                    .timestamp(Instant.now().toString())
                                                    .build()))
                                    .pendingRequest(PendingRequest.builder()
                                            .arguments(params)
                                            .build())
                                    .build();
                        }

                        if(!params.containsKey("toIBAN")){
                            params.put("toIBAN", savedAccounts.get(0).getOrDefault("accountIBAN", "toIBAN"));
                        }
                        if(!params.containsKey("savedRecipient")){
                            params.put("savedRecipient", savedAccounts.get(0));
                        }

                        // ✅ 1️⃣ Kullanıcı alıcı ismini söyledi, ama kendi hesabını belirtmediyse
                        if ((request.getArguments().get("fromIBAN") == null || request.getArguments().get("fromIBAN").toString().isBlank())) {
                            // &&(!isMissing(params, "query") || (isMissing(params, "amount") || request.getArguments().get("amount") != null))
                            log.info("ℹ️ Recipient resolved, but sender account missing. Asking user to pick one.");
                            Map<String, Object> getAccountParams = new HashMap<>(fc.args().orElse(Map.of()));
                            getAccountParams.put("functionName", "get_user_accounts");
                            getAccountParams.put("X-User-Id", request.getUserId());
                            getAccountParams.put("X-User-Email", request.getUserEmail());
                            Object getAccountsExecResult = service.execute(getAccountParams);
                            Map<String, Object> getAccountsResult = responseMapper.toResultMap(getAccountsExecResult);

                            Object dataObj = getAccountsResult.get("data");
                            List<Map<String, Object>> accountOptions = new ArrayList<>();

                            if (dataObj instanceof Map<?, ?> dataMap) {
                                Object accountsObj = dataMap.get("accounts");

                                if (accountsObj instanceof List<?> accountList) {
                                    accountOptions = accountList.stream()
                                            .map(acc -> objectMapper.convertValue(acc, new TypeReference<Map<String, Object>>() {
                                            }))
                                            .collect(Collectors.toList());
                                }
                            }
                            if (isMissing(params, "amount") && isMissing(request.getArguments(), "amount")) {
                                return McpResponse.builder()
                                        .messages(List.of(
                                                Message.builder()
                                                        .id(UUID.randomUUID().toString())
                                                        .role("assistant")
                                                        .type("text")
                                                        .content("Lütfen göndermek istediğiniz tutarı belirtin:")
                                                        .timestamp(Instant.now().toString())
                                                        .build()))
                                        .pendingRequest(PendingRequest.builder()
                                                .function("get_user_accounts") // Frontend bunu render eder
                                                .options(accountOptions)
                                                .arguments(params)
                                                .build())
                                        .build();
                            }

                            return McpResponse.builder()
                                    .messages(List.of(
                                            Message.builder()
                                                    .id(UUID.randomUUID().toString())
                                                    .role("assistant")
                                                    .type(getAccountsResult.getOrDefault("type","get_user_accounts").toString())
                                                    .content("Lütfen para göndermek istediğiniz hesabınızı seçin:")
                                                    .data(dataObj)
                                                    .timestamp(Instant.now().toString())
                                                    .build()))
                                    .pendingRequest(PendingRequest.builder()
                                            .function("get_user_accounts") // Frontend bunu render eder
                                            .options(accountOptions)
                                            .arguments(params)
                                            .build())
                                    .build();
                        }

                        // ✅ 2️⃣ Eğer kullanıcı kendi hesabını da belirtmişse → doğrudan onay ekranı
                        Map<String, Object> account = savedAccounts.get(0);
                        String recipientName = account.get("firstName") + " " + account.get("lastName");
                        String iban = (String) account.get("accountIBAN");
                        String amount = String.valueOf(params.getOrDefault("amount", "belirtilmemiş"));
                        String description = String.valueOf(params.getOrDefault("description", ""));

                        String confirmationMessage = String.format("""
                                💸 %s adlı kişiye %s IBAN numarasına %s tutarında para göndermek üzeresiniz.
                                Açıklama: %s
                                Bu işlemi onaylıyor musunuz? (Evet / Hayır)
                                """, recipientName, iban, amount, description.isBlank() ? "—" : description);

                        return McpResponse.builder()
                                .messages(List.of(
                                        Message.builder()
                                                .id(UUID.randomUUID().toString())
                                                .role("assistant")
                                                .type("confirm_transfer")
                                                .content(confirmationMessage)
                                                .timestamp(Instant.now().toString())
                                                .build()))
                                .pendingRequest(PendingRequest.builder()
                                        .function("confirm_transfer")
                                        .arguments(params)
                                        /*.arguments(Map.of(
                                                "toIBAN", iban,
                                                "toFirstName", account.get("firstName"),
                                                "toLastName", account.get("lastName"),
                                                "amount", amount,
                                                "fromIBAN", params.get("fromIBAN"),
                                                "description", description,
                                                "recipient", params.get("recipient"),

                                        ))*/
                                        .build())
                                .build();
                    }

                    // ✅ 3️⃣ Eğer kullanıcı CONFIRM_TRANSFER onayını verdiyse
                    if (functionName.equals("transfer_money")) {
                        // 1) Son asistan mesajı confirm_transfer değilse => asla yürütme
                        Optional<Map<String, Object>> confirmIntent = missingInputResolver.resolve("transfer_money", params, request);

                        if(confirmIntent.isPresent()){
                            var opt = confirmIntent.get();
                            if (opt.get("options") instanceof List<?> list &&
                                    !list.isEmpty() &&
                                    ((Map<?, ?>) list.get(0)).get("intent").equals("CONFIRM")){

                                ServiceHandler transferService = serviceRegistry.getService("transfer_money");
                                Object execResult = transferService.execute(params);
                                Map<String, Object> result = responseMapper.toResultMap(execResult);

                                return McpResponse.builder()
                                        .messages(List.of(Message.builder()
                                                .id(UUID.randomUUID().toString())
                                                .role("assistant")
                                                .type("text")
                                                .content("✅ Para transferi isteğiniz başarıyla gönderildi.")
                                                .timestamp(Instant.now().toString())
                                                .build()))
                                        .build();
                            }


                            if (opt.containsKey("message")) {
                                Map<String, Object> msgMap = (Map<String, Object>) opt.get("message");
                                return McpResponse.builder()
                                        .messages(List.of(Message.builder()
                                                .id((String) msgMap.get("id"))
                                                .role((String) msgMap.get("role"))
                                                .type((String) msgMap.get("type"))
                                                .content((String) msgMap.get("content"))
                                                .timestamp((String) msgMap.get("timestamp"))
                                                .build()))
                                        .build();
                            }
                        }

                        /*boolean lastAssistantWasConfirm = request.getMessages().stream()
                                .filter(m -> "assistant".equalsIgnoreCase(m.getRole()))
                                .reduce((first, second) -> second)
                                .map(m -> "confirm_transfer".equalsIgnoreCase(m.getType()))
                                .orElse(false);*/


                        /*if (!lastAssistantWasConfirm) {
                            // Onay akışına zorla
                            return McpResponse.builder()
                                    .messages(List.of(Message.builder()
                                            .id(UUID.randomUUID().toString())
                                            .role("assistant")
                                            .type("confirm_transfer")
                                            .content("Bu işlemi onaylıyor musunuz? (Evet / Hayır)")
                                            .timestamp(Instant.now().toString())
                                            .build()))
                                    .pendingRequest(PendingRequest.builder()
                                            .function("confirm_transfer")
                                            .arguments(params)
                                            .build())
                                    .build();
                        }*/

                        /*// 2) Buraya geldiysek gerçekten confirm ekranından geliyoruz → şimdi sınıflandır
                        Optional<Map<String, Object>> confirmIntent =
                                missingInputResolver.resolve("transfer_money", params, request);

                        if (confirmIntent.isPresent()
                                && confirmIntent.get().get("options") instanceof List<?> list
                                && !list.isEmpty()
                                && "CONFIRM".equals(((Map<?, ?>) list.get(0)).get("intent"))) {

                            var transferService = serviceRegistry.getService("transfer_money");
                            var execResult = transferService.execute(params);
                            var result = responseMapper.toResultMap(execResult);
                            return McpResponse.builder()
                                    .messages(List.of(Message.builder()
                                            .id(UUID.randomUUID().toString())
                                            .role("assistant")
                                            .type("text")
                                            .content("✅ Para transferi isteğiniz başarıyla gönderildi.")
                                            .timestamp(Instant.now().toString())
                                            .build()))
                                    .build();
                        }*/

                        // Belirsizse
                        return McpResponse.builder()
                                .messages(List.of(Message.builder()
                                        .id(UUID.randomUUID().toString())
                                        .role("assistant")
                                        .type("text")
                                        .content("Lütfen işlemi onaylamak için 'evet' veya iptal etmek için 'hayır' yazın.")
                                        .timestamp(Instant.now().toString())
                                        .build()))
                                .pendingRequest(PendingRequest.builder()
                                        .function("CONFIRM_TRANSFER")
                                        .arguments(params)
                                        .build())
                                .build();
                    }

                    Object execResult = service.execute(params);
                    Map<String, Object> result = responseMapper.toResultMap(execResult);
                    responseStream.close();

                    Message msg = Message.builder()
                            .id(UUID.randomUUID().toString())
                            .role("assistant")
                            .timestamp(Instant.now().toString())
                            .type((String) result.getOrDefault("type", "text"))
                            .content((String) result.getOrDefault("content", ""))
                            .data(result.get("data"))
                            .build();

                    PendingRequest pendingRequest = PendingRequest.builder()
                            .function(result.getOrDefault("type", "text").toString())
                            .arguments(params)
                            .build();

                    return McpResponse.builder()
                            .messages(List.of(msg))
                            .pendingRequest(pendingRequest)
                            .build();
                } else {
                    String text = part.text().orElse("");
                    if (!text.isEmpty()) {
                        sb.append(text);
                    }
                }
            }
        }

        responseStream.close();

// Eğer sadece text üretildiyse (function çağrısı yoksa)
        return McpResponse.builder()
                .messages(List.of(
                        Message.builder()
                                .id(UUID.randomUUID().toString())
                                .role("assistant")
                                .type("text")
                                .content(sb.toString())
                                .timestamp(Instant.now().toString())
                                .build()
                ))
                .build();
    }

    private boolean isMissing(Map<String, Object> params, String key) {
        return !params.containsKey(key) || params.get(key) == null || params.get(key).toString().isBlank();
    }

    private McpResponse askForSenderAccount(Map<String, Object> params) {
        return McpResponse.builder()
                .messages(List.of(
                        Message.builder()
                                .id(UUID.randomUUID().toString())
                                .role("assistant")
                                .type("text")
                                .content("Lütfen para göndermek istediğiniz hesabı seçin:")
                                .timestamp(Instant.now().toString())
                                .build()))
                .pendingRequest(PendingRequest.builder()
                        .function("get_user_accounts") // front-end account_selection render edecek
                        .arguments(params)
                        .build())
                .build();
    }

    private McpResponse askForRecipientAccount(Map<String, Object> params) {
        return McpResponse.builder()
                .messages(List.of(
                        Message.builder()
                                .id(UUID.randomUUID().toString())
                                .role("assistant")
                                .type("text")
                                .content("Lütfen para göndermek istediğiniz kişiyi seçin veya adını yazın:")
                                .timestamp(Instant.now().toString())
                                .build()))
                .pendingRequest(PendingRequest.builder()
                        .function("get_saved_accounts") // front-end saved_account_selection render edecek
                        .arguments(params)
                        .build())
                .build();
    }

    private List<Tool> getAllTools() {
        List<Tool> tools = new ArrayList<>();

        // Transaction List Tool
        tools.add(Tool.builder()
                .functionDeclarations(ImmutableList.of(
                        FunctionDeclaration.builder()
                                .name("transaction_list")
                                .description("""
                                        Retrieves a user's transaction history for a specific account. 
                                        This function is used when the user asks to view their previous transactions, such as 
                                        "show my last 5 transactions" or "list my income transactions for this month".
                                        
                                        Parameters:
                                        - accountId (string, required): The account identifier for which transactions will be listed. 
                                          If not provided, the system should ask the user to select one of their available accounts.
                                        - page (integer, default: 0): The page index for paginated results. Usually starts at 0.
                                        - size (integer, default: 3): The number of transactions to return. 
                                          If the user specifies a count (e.g., "last 5 transactions"), use that number.
                                        - type (string, optional): Filters transactions by type. 
                                          Possible values: "EXPENSE" (money out), "INCOME" (money in), or "ALL" (no filtering).
                                        - dateRange (string, optional): Filters transactions by date. 
                                          Possible values: "WEEK", "MONTH", or "ALL" (no time filter).
                                        
                                        Response:
                                        Returns a paginated transaction list, including:
                                        - transactions: List of TransactionDTO objects containing transaction details.
                                        - totalElements: Total number of transactions available.
                                        - totalPages: Total number of pages for pagination.
                                        
                                        Example usage:
                                        User says "Show my last 5 expense transactions from last month" → 
                                        {
                                          "accountId": "",
                                          "page": 0,
                                          "size": 5,
                                          "type": "EXPENSE",
                                          "dateRange": "MONTH"
                                        }
                                        """)
                                .parameters(Schema.fromJson("""
                                        {
                                          "type": "object",
                                          "properties": {
                                            "accountId": {
                                              "type": "string",
                                              "description": "The account ID whose transactions will be listed"
                                            },
                                            "page": {
                                              "type": "integer",
                                              "description": "Page index for paginated results"
                                            },
                                            "size": {
                                              "type": "integer",
                                              "description": "Number of transactions to return per page"
                                            },
                                            "type": {
                                              "type": "string",
                                              "enum": ["EXPENSE", "INCOME", "ALL"],
                                              "description": "Transaction type filter"
                                            },
                                            "dateRange": {
                                              "type": "string",
                                              "enum": ["WEEK", "MONTH", "ALL"],
                                              "description": "Date range filter"
                                            }
                                          },
                                          "required": ["accountId"]
                                        }
                                        """))
                                .build()
                ))
                .build());

        tools.add(Tool.builder()
                .functionDeclarations(ImmutableList.of(
                        FunctionDeclaration.builder()
                                .name("transfer_money")
                                .description("""
                                        Initiates a money transfer from one account to another.
                                        
                                        This function is triggered when the user wants to send money, 
                                        such as "transfer 500 TL to Ahmet", "send $200 to IBAN TR12...", 
                                        or "make a payment to my brother’s account".
                                        
                                        This function is typically called after resolving the recipient using `get_saved_accounts`,
                                        and it requires all contextual fields (fromIBAN, toIBAN, amount, description).
                                        
                                        Parameters:
                                        - fromIBAN (string, required): The IBAN of the sender’s account (the source account).
                                          If not provided, the system should ask the user which account to transfer from.
                                        - toIBAN (string, required): The recipient’s IBAN (the destination account).
                                          The user may specify it directly or mention the recipient by name if known.
                                        - amount (number, required): The amount of money to transfer.
                                        - description (string, optional): Optional note or transfer explanation.
                                        - toFirstName (string, optional): Receiver’s first name.
                                        - toSecondName (string, optional): Receiver’s middle name, if any.
                                        - toLastName (string, optional): Receiver’s last name.
                                        
                                        Response:
                                        Returns an immediate acknowledgment (BaseResponse) confirming that 
                                        the transfer request has been received successfully. 
                                        The actual transfer result (success/failure) is sent asynchronously via WebSocket notification.
                                        
                                        Response fields:
                                        - status (string): "1" if the transfer request is accepted.
                                        - processCode (string): Business code for the operation (e.g., "H-0001").
                                        - processMessage (string): Human-readable status message ("SUCCESS", "INSUFFICIENT FUNDS", etc.).
                                        
                                        Example usage:
                                        User says:
                                        - "Send 1000 TL to Ali Yılmaz"
                                        - "Transfer 50 USD from my savings account to TR123..."
                                        - "Pay 250 TL to my rent account"
                                        → function: transfer_money({
                                            "fromIBAN": "TRxx...",
                                            "toIBAN": "TRyy...",
                                            "amount": 1000,
                                            "description": "Rent payment",
                                            "toFirstName": "Ali",
                                            "toLastName": "Yılmaz"
                                          })
                                        """)
                                .parameters(Schema.fromJson("""
                                        {
                                          "type": "object",
                                          "properties": {
                                            "fromIBAN": {
                                              "type": "string",
                                              "description": "Sender’s IBAN (source account)"
                                            },
                                            "toIBAN": {
                                              "type": "string",
                                              "description": "Recipient’s IBAN (destination account)"
                                            },
                                            "amount": {
                                              "type": "number",
                                              "description": "The amount of money to transfer"
                                            },
                                            "description": {
                                              "type": "string",
                                              "description": "Optional note or transfer description"
                                            },
                                            "toFirstName": {
                                              "type": "string",
                                              "description": "Recipient’s first name"
                                            },
                                            "toSecondName": {
                                              "type": "string",
                                              "description": "Recipient’s middle name (if any)"
                                            },
                                            "toLastName": {
                                              "type": "string",
                                              "description": "Recipient’s last name"
                                            }
                                          },
                                          "required": ["fromIBAN", "toIBAN", "amount"]
                                        }
                                        """))
                                .build()
                ))
                .build());

        tools.add(Tool.builder()
                .functionDeclarations(ImmutableList.of(
                        FunctionDeclaration.builder()
                                .name("get_saved_accounts")
                                .description("""
                                        Retrieves a list of saved recipient accounts (saved recipients), not the user's own accounts.
                                        
                                        This function is used when the assistant needs to resolve a recipient mentioned by name or nickname (e.g., "Ali'ye 100 TL gönder",
                                        "para gönder Ali", "send 50 to 'ev'") into an IBAN or saved recipient entry.
                                        
                                        Request:
                                        - No required parameters: user identity is taken from request headers (e.g., X-User-Id).
                                        - Optional parameter: query (string) — text used to search saved recipients by name, nickname or label.
                                        
                                        Response:
                                        Returns an object containing:
                                        - savedAccounts: List of SavedAccountDTO objects representing recipient entries:
                                          - id (string)
                                          - nickname (string)
                                          - accountIBAN (string)
                                          - firstName (string)
                                          - secondName (string)
                                          - lastName (string)
                                        Example usage:
                                        - When user says "Ali'ye 100 TL gönder", assistant may call get_saved_accounts({ "query": "Ali" }) to find matching saved recipients,
                                          then pick the best match and call transfer_money(...) with the resolved toIBAN.
                                        """)
                                .parameters(Schema.fromJson("""
                                        {
                                          "type": "object",
                                          "properties": {
                                            "query": {
                                              "type": "string",
                                              "description": "Optional name or nickname to filter saved recipients"
                                            }
                                          },
                                          "required": []
                                        }
                                        """))
                                .build()
                ))
                .build());

        // Get Accounts Tool
        tools.add(Tool.builder()
                .functionDeclarations(ImmutableList.of(
                        FunctionDeclaration.builder()
                                .name("get_user_accounts")
                                .description("""
                                        Retrieves the list of accounts belonging to the authenticated user.
                                        
                                        This function is triggered when the user requests to see their account information,
                                        such as "show my accounts", "list all my bank accounts", or "display my balances".
                                        
                                        If you have accountId or fromIBAN you does not need to call this function.
                                        
                                        The request does not require explicit parameters because user identity is
                                        automatically resolved from headers by the request interceptor.
                                        
                                        Response:
                                        Returns a list of account objects with balance, currency, and owner name information.
                                        
                                        Response fields:
                                        - accounts: A list of AccountDTO objects containing:
                                          - id (string): The unique account ID.
                                          - iban (string): The International Bank Account Number.
                                          - name (string): The account name or description.
                                          - balance (number): The current available balance.
                                          - currency (string): The account currency (e.g., TRY, USD, EUR).
                                        - firstName (string): Account owner's first name.
                                        - secondName (string, optional): Account owner's middle name, if available.
                                        - lastName (string): Account owner's last name.
                                        
                                        Example usage:
                                        User says:
                                        - "Show all my accounts"
                                        - "List my TRY and USD accounts"
                                        - "What’s the balance in my main account?"
                                        → function: get_user_accounts()
                                        """)
                                .parameters(Schema.fromJson("""
                                        {
                                          "type": "object",
                                          "properties": {},
                                          "required": []
                                        }
                                        """))
                                .build()
                ))
                .build());

        tools.add(Tool.builder()
                .functionDeclarations(ImmutableList.of(
                        FunctionDeclaration.builder()
                                .name("get_account_detail")
                                .description("""
                                        Retrieves detailed information for a specific account by its ID.
                                        
                                        This function is used when the user requests to view details of a single account,
                                        such as "show details of my main account", "display my TRY account balance",
                                        or "show information for account ending with 1234".
                                        
                                        Parameters:
                                        - accountId (string, required): The unique identifier of the account 
                                          whose details will be retrieved. 
                                          If not provided, the system should ask the user to select or specify
                                          which account they mean.
                                        
                                        Response:
                                        Returns detailed information about the specified account.
                                        
                                        Response fields:
                                        - account: An AccountDTO object containing:
                                          - id (string): The unique account ID.
                                          - iban (string): The account’s IBAN.
                                          - name (string): The account name or description.
                                          - balance (number): The current available balance.
                                          - currency (string): The account currency (e.g., TRY, USD, EUR).
                                        
                                        Example usage:
                                        User says:
                                        - "Show details of my savings account"
                                        - "What’s the balance in my TRY account?"
                                        - "Display the IBAN of account 1"
                                        → function: get_account_detail({ "accountId": "..." })
                                        """)
                                .parameters(Schema.fromJson("""
                                        {
                                          "type": "object",
                                          "properties": {
                                            "accountId": {
                                              "type": "string",
                                              "description": "The account ID for which detailed information is requested"
                                            }
                                          },
                                          "required": ["accountId"]
                                        }
                                        """))
                                .build()
                ))
                .build());

        return tools;
    }
}