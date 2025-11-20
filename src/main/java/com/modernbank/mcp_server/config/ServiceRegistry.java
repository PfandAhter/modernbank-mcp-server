package com.modernbank.mcp_server.config;

import com.modernbank.mcp_server.service.ServiceHandler;
import com.modernbank.mcp_server.service.impl.AccountService;
import com.modernbank.mcp_server.service.impl.PaymentService;
import com.modernbank.mcp_server.service.impl.TransactionService;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

@Component
public class ServiceRegistry {

    private final Map<String, ServiceHandler> services = new HashMap<>();

    public ServiceRegistry(
            TransactionService transactionService,
            PaymentService paymentService,
            AccountService accountService
    ) {
        // ✅ Dinamik olarak servisleri kaydediyoruz
        register("transaction_list", transactionService);
        register("get_user_accounts", accountService);
        register("get_user_account_details", accountService);
        register("get_saved_accounts", accountService);
        register("transfer_money", transactionService); //TODO: HAndle et bunu duzelt...
    }

    public void register(String name, ServiceHandler handler) {
        services.put(name, handler);
    }

    public ServiceHandler getService(String functionName) {
        ServiceHandler service = services.get(functionName);
        if (service == null)
            throw new IllegalArgumentException("Unknown function: " + functionName);
        return service;
    }

    public Set<String> getRegisteredFunctions() {
        return services.keySet();
    }
}