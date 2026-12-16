package com.minibank.account.domain.controller;

import com.minibank.account.domain.Account;
import com.minibank.account.domain.AccountRepo;
import com.minibank.account.domain.dto.AccountResponse;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccountController {

    private final AccountRepo accountRepo;

    public AccountController(AccountRepo accountRepo){
        this.accountRepo =  accountRepo;
    }

    @RequestMapping(value = "v1/accounts/{number}", method = RequestMethod.GET)
    public AccountResponse getAccount(@PathVariable String number){
        Account account = accountRepo.findById(number).orElseThrow();
        return AccountResponse.genAccResponse(account);
    }
}
