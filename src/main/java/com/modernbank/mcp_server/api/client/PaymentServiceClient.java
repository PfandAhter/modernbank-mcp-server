package com.modernbank.mcp_server.api.client;

import com.modernbank.mcp_server.api.request.TransferRequest;
import com.modernbank.mcp_server.api.response.TransferResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "payment-service", url = "${services.payment.url}")
public interface PaymentServiceClient {

    @PostMapping("/api/transfer")
    TransferResponse transfer(
            @RequestHeader("Authorization") String authorization,
            @RequestBody TransferRequest request
    );
}
