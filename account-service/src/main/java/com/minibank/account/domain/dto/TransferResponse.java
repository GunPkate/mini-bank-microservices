package com.minibank.account.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record TransferResponse(
        String fromAccountNo,
        String toAccountNo,
        BigDecimal amount,
        String status,
        Instant completedAt
) {}