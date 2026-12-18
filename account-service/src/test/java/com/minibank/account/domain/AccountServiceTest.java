package com.minibank.account.domain;

import com.minibank.account.TestcontainersConfiguration;
import com.minibank.account.domain.exception.subexception.AccountFrozenException;
import com.minibank.account.domain.exception.subexception.SameAccountTransferException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AccountServiceTest {

    @Autowired
    AccountService service;
    @Autowired
    AccountRepo repo;

    @BeforeEach
    void cleanUp() {
        repo.deleteAll();
    }

    @Test
    void transferMovesMoneyBetweenAccounts() {
        repo.save(new Account("1111111111", new BigDecimal("1000.00")));
        repo.save(new Account("2222222222", new BigDecimal("1000.00")));

        service.transferInitiate("1111111111", "2222222222", new BigDecimal("500.00"));

        assertThat(repo.findById("1111111111").orElseThrow().getBalance()).isEqualByComparingTo("500.00");
        assertThat(repo.findById("2222222222").orElseThrow().getBalance()).isEqualByComparingTo("1500.00");
    }

    @Test
    void failedTransferRollsBack() {
        Account frozen = new Account("1111111111", new BigDecimal("1000.00"));
        frozen.freezeAccount();
        repo.save(frozen);
        repo.save(new Account("2222222222", new BigDecimal("1000.00")));

        assertThatThrownBy(() -> service.transferInitiate("1111111111", "2222222222", new BigDecimal("500.00")))
                .isInstanceOf(AccountFrozenException.class);

        assertThat(repo.findById("1111111111").orElseThrow().getBalance()).isEqualByComparingTo("1000.00");
        assertThat(repo.findById("2222222222").orElseThrow().getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void failedTransferSameAccount() {
        repo.save(new Account("2222222222", new BigDecimal("1000.00")));
        assertThatThrownBy(() -> service.transferInitiate("2222222222", "2222222222", new BigDecimal("500.00")))
                .isInstanceOf(SameAccountTransferException.class);

        assertThat(repo.findById("2222222222").orElseThrow().getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void openAccountSaveWithGeneratedValidNumber() {
        Account acc = service.openAccount("cust-001", AccountType.FIXED, new BigDecimal("1000.00"));
        assertThat(LuhnAccountNumberGenerator.isValid(acc.getAccountNo())).isTrue();
        assertThat(repo.findById(acc.getAccountNo())).isPresent();
    }
}
