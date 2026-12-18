package com.minibank.account.domain.controller;

import com.minibank.account.domain.Account;
import com.minibank.account.domain.AccountRepo;
import com.minibank.account.domain.AccountService;
import com.minibank.account.domain.dto.AccountResponse;
import com.minibank.account.domain.dto.CreateAccountRequest;
import com.minibank.account.domain.exception.subexception.AccountNotFoundException;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
public class AccountController {

    private final AccountRepo accountRepo;
    private final AccountService accountService;
    public AccountController(AccountRepo accountRepo, AccountService accountService){
        this.accountRepo =  accountRepo;
        this.accountService = accountService;
    }

    @RequestMapping(value = "v1/accounts", method = RequestMethod.POST)
    public ResponseEntity<AccountResponse> createAccount(@Valid @RequestBody CreateAccountRequest request){
        Account account = accountService.openAccount(request.customerId(), request.accountType(), request.initialDeposit());
        URI location = URI.create("v1/accounts/"+account.getAccountNo());
        return ResponseEntity.created(location).body(AccountResponse.genAccResponse(account));
    }

    @RequestMapping(value = "v1/accounts/{number}", method = RequestMethod.GET)
    public AccountResponse getAccount(@PathVariable String number){
        Account account = accountRepo.findById(number).orElseThrow(()-> new AccountNotFoundException(number));
        return AccountResponse.genAccResponse(account);
    }
}
