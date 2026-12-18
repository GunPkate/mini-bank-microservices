package com.minibank.account.domain.controller;

import com.minibank.account.domain.Account;
import com.minibank.account.domain.AccountService;
import com.minibank.account.domain.dto.AccountResponse;
import com.minibank.account.domain.dto.CreateAccountRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/v1/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(@Valid @RequestBody CreateAccountRequest request) {
        Account account = accountService.openAccount(
                request.customerId(), request.accountType(), request.initialDeposit());
        URI location = URI.create("/v1/accounts/" + account.getAccountNo());
        return ResponseEntity.created(location).body(AccountResponse.genAccResponse(account));
    }

    @GetMapping("/{number}")
    public AccountResponse getAccount(@PathVariable String number) {
        return AccountResponse.genAccResponse(accountService.getAccount(number));
    }
}