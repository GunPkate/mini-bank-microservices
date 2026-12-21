package com.minibank.account.domain.controller;

import com.minibank.account.domain.AccountService;
import com.minibank.account.domain.dto.TransferRequest;
import com.minibank.account.domain.dto.TransferResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/v1/transfers")
public class TransferController {

    private final AccountService accountService;

    public TransferController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    public TransferResponse transfer(@Valid @RequestBody TransferRequest request) {
        accountService.transferInitiate(request.reference(), request.fromAccountNo(), request.toAccountNo(), request.amount());
        return new TransferResponse(request.fromAccountNo(), request.toAccountNo(),
                request.amount(), "COMPLETED", Instant.now());
    }
}
