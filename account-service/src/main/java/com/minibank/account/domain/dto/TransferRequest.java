package com.minibank.account.domain.dto;

import java.util.UUID;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

public record TransferRequest(
        @NotBlank @Pattern(regexp = "\\d{10}", message = "must be 10 digits")
        String fromAccountNo,

        @NotBlank @Pattern(regexp = "\\d{10}", message = "must be 10 digits")
        String toAccountNo,

        @NotNull
        @DecimalMin(value = "0.01", message = "must be at least 0.01")
        @Digits(integer = 17, fraction = 2, message = "max 2 decimal places")
        BigDecimal amount,
        UUID reference           // optional: makes the transfer idempotent (transfer-service sends its transfer id)
) {}