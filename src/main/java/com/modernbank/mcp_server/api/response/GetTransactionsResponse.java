package com.modernbank.mcp_server.api.response;

import com.modernbank.mcp_server.api.dto.TransactionDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class GetTransactionsResponse{

    private List<TransactionDTO> transactions;

    private Long totalElements;

    private int totalPages;
}