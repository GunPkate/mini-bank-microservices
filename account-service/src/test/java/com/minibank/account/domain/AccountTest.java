package com.minibank.account.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class AccountTest {

    @Test
    void debitReducesBalance() {
        Account account = new Account("1234567890", new BigDecimal("1000.00"));

        account.debit(new BigDecimal("300.00"));

        assertThat(account.getBalance()).isEqualByComparingTo("700.00");
    }
}
