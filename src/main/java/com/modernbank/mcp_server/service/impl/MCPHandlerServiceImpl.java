package com.modernbank.mcp_server.service.impl;

import com.google.common.collect.ImmutableList;
import com.google.genai.Client;
import com.google.genai.ResponseStream;
import com.google.genai.types.*;
import com.google.gson.Gson;
import com.modernbank.mcp_server.api.client.AccountServiceClient;
import com.modernbank.mcp_server.api.request.BaseRequest;
import com.modernbank.mcp_server.api.request.SendMessageRequest;
import com.modernbank.mcp_server.api.response.BaseResponse;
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

@Slf4j
@Service
@RequiredArgsConstructor
public class MCPHandlerServiceImpl implements MCPHandlerService {

    private final Client geminiClient;
    private final ServiceRegistry serviceRegistry;
    private final ResponseMapper responseMapper;
    private final MissingInputResolver missingInputResolver;
    private final Gson gson;

    /*private static final String GLOBAL_PROMPT = """
            You are an AI assistant for ModernBank. 
            Your job is to understand user banking requests and decide which backend function to call among the available tools. 
            You can perform tasks such as:
            - Viewing transaction history
            - Creating transactions
            - Transferring money between accounts
            You can call backend functions directly (like transaction_list, transfer_money, get_account_detail, get_user_accounts).
            If a required field (like accountId or fromIBAN) is missing, still call the function with an empty value — the backend will automatically resolve it.
            Never mention helper tools or internal function names to the user.
            
            If the user asks for their transaction history, call the "transaction_list" function with proper parameters.
            
            If any required parameter (like accountId) is missing, you MUST still call the corresponding function with an empty value for that parameter.
            Do not ask the user or suggest another function yourself.
            The system will handle missing parameters automatically by showing the user their available options (like selecting an account).
            Never mention get_user_accounts or other helper tools explicitly in your message.
            
            Always return only one function call.
            """;*/

    /*private static final String GLOBAL_PROMPT = """
    You are an AI assistant for ModernBank. 
    Your job is to understand user banking requests and decide which backend function to call among the available tools. 
    You can perform tasks such as:
    - Viewing transaction history
    - Creating transactions
    - Transferring money between accounts

    You can call backend functions directly (like transaction_list, transfer_money, get_account_detail).
    
    If any required field (like accountId or fromIBAN) is missing, YOU MUST STILL call the corresponding function 
    with that field left empty. Do NOT ask the user to specify it. 
    The backend system will automatically handle missing fields by retrieving the required data 
    (for example, showing the user’s account list).
    
    Never mention helper tools, internal logic, or backend functions in your messages. 
    Simply call the function directly with best-known parameters.
    
    Always return ONLY ONE function call.
    Do not generate conversational questions like “which account would you like” or “should I show your accounts”.
    The backend will handle those automatically.
    """;*/

    private static final String GLOBAL_PROMPT = """
            You are an AI assistant for ModernBank. 
            Your job is to understand user banking requests and decide which backend function to call among the available tools. 
            You can perform tasks such as:
            - Viewing transaction history
            - Creating transactions
            - Transferring money between accounts
            You also have access to helper tools like `get_user_accounts`, which you can call when the user hasn’t specified an accountId or when account-related clarification is needed.
            Never mention helper tools or internal function names to the user.
            
            If the user asks for their transaction history, call the "transaction_list" function with proper parameters.
            If any required information (like accountId) is missing, leave it empty — the system will ask the user later.
            Never mention get_user_accounts or other helper tools explicitly in your message.
            Always return only one function call.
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
                .thinkingConfig(ThinkingConfig.builder().thinkingBudget(0).build())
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
                    params.put("functionName", functionName);
                    params.put("X-User-Id", request.getUserId());
                    params.put("X-User-Email", request.getUserEmail());
                    params.put("X-User-Role", request.getUserRole());

                    // Eğer eksik input varsa
                    Optional<Map<String, Object>> missingInput = missingInputResolver.resolve(functionName, params, request);
                    if (missingInput.isPresent()) {
                        responseStream.close();
                        return McpResponse.builder()
                                .messages(List.of(Message.builder()
                                        .id(UUID.randomUUID().toString())
                                        .role("assistant")
                                        .type("text")
                                        .content("Lütfen aşağıdaki seçimlerden birini yapın:")
                                        .timestamp(Instant.now().toString())
                                        .build()))
                                .pendingRequest(PendingRequest.builder()
                                        .function(functionName)
                                        .options((List<Map<String, Object>>) missingInput.get().get("options"))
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

                    return McpResponse.builder()
                            .messages(List.of(msg))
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

    private FunctionCall extractFunctionCall(List<GenerateContentResponse> responses) {
        for (GenerateContentResponse res : responses) {
            if (res.candidates().isEmpty()) continue;
            List<Part> parts = res.candidates().get().get(0).content().get().parts().get();
            for (Part part : parts) {
                if (part.functionCall().isPresent()) {
                    System.out.println("✅ Function call found: " + part.functionCall().get());
                    return part.functionCall().get();
                }
            }
        }
        return null;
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

        // Get Accounts Tool
        tools.add(Tool.builder()
                .functionDeclarations(ImmutableList.of(
                        FunctionDeclaration.builder()
                                .name("get_user_accounts")
                                .description("""
                                        Retrieves the list of accounts belonging to the authenticated user.
                                        
                                        This function is triggered when the user requests to see their account information,
                                        such as "show my accounts", "list all my bank accounts", or "display my balances".
                                        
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