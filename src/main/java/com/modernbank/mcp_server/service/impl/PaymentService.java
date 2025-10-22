package com.modernbank.mcp_server.service.impl;

import com.modernbank.mcp_server.api.client.PaymentServiceClient;
import com.modernbank.mcp_server.api.request.TransferRequest;
import com.modernbank.mcp_server.api.response.TransferResponse;
import com.modernbank.mcp_server.service.ServiceHandler;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class PaymentService implements ServiceHandler {

    private final PaymentServiceClient paymentClient;
//    private final JwtUtil jwtUtil;

    @Override
    public Object execute(Map<String, Object> parameters) {
        String jwt = (String) parameters.get("jwt");
        String toAccount = (String) parameters.get("to_account");
        double amount = ((Number) parameters.get("amount")).doubleValue();
        String description = (String) parameters.getOrDefault("description", "Para transferi");

        // JWT'den hesap numarası çıkar
//        String fromAccount = jwtUtil.extractAccountNumber(jwt);
        String fromAccount = "";

        // Transfer request hazırla
        TransferRequest request = new TransferRequest(
                fromAccount,
                toAccount,
                amount,
                description
        );

        // Feign client ile servise istek at
        try {
            return paymentClient.transfer("Bearer " + jwt, request);
        } catch (FeignException e) {
            // Hata durumunda kullanıcı dostu response dön
            TransferResponse errorResponse = new TransferResponse();
            errorResponse.setSuccess(false);
            errorResponse.setMessage("Transfer başarısız: " + e.getMessage());
            return errorResponse;
        }
    }
}
