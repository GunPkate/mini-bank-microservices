package com.minibank.account.domain.controller;

import com.minibank.account.domain.AccountService;
import com.minibank.account.domain.dto.TransferRequest;
import com.minibank.account.domain.dto.TransferResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
public class TransferController {

    AccountService accountService;

    TransferController(AccountService accountService){
        this.accountService = accountService;
    }

    @RequestMapping(value = "v1/transfer",method = RequestMethod.POST)
    public TransferResponse transfer(@Valid @RequestBody TransferRequest request){
        accountService.transferInitiate(request.fromAccountNo(), request.toAccountNo(), request.amount());
        return new TransferResponse(request.fromAccountNo(), request.toAccountNo(), request.amount(), "COMPLETED", Instant.now());
    }
}
