package com.minibank.account.domain.dto;

import com.minibank.account.domain.AccountType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreateAccountRequest(
        @NotBlank
        String customerId,

        @NotNull
        AccountType accountType,

        @NotNull
        @DecimalMin("500.00")
        @Digits(integer = 17, fraction = 2)
        BigDecimal initialDeposit
) {}
