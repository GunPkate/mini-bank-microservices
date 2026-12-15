package com.minibank.account.domain;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class AccountTest {

    private final AccountRepo repo = mock(AccountRepo.class);           // Mockito
    private final AccountService service = new AccountService(repo);

    @Test
    void debitReducesBalance() {
        Account account = new Account("1234567890", new BigDecimal("1000.00"));
        account.debit(new BigDecimal("300.00"));
        assertThat(account.getBalance()).isEqualByComparingTo("700.00");
    }

    @Test
    void debitMoreThanBalanceThrows() {
        Account account = new Account("1234567890", new BigDecimal("1000.00"));
        assertThatThrownBy(() -> account.debit(new BigDecimal("1000.01"))).isInstanceOf(IllegalArgumentException.class);
        assertThat(account.getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void debitZeroOrNegativeThrows() {
        Account account = new Account("1234567890", new BigDecimal("1000.00"));
        assertThatThrownBy(() -> account.credit(new BigDecimal("-500"))).isInstanceOf(IllegalArgumentException.class);
        assertThat(account.getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void creditIncreaseBalance() {
        Account account = new Account("1234567890", new BigDecimal("1000.00"));
        account.credit(new BigDecimal("500"));
        assertThat(account.getBalance()).isEqualByComparingTo("1500.00");
    }

    @Test
    void frozenAccountCannotBeDebited() {
        Account account = new Account("1234567890", new BigDecimal("1000.00"));
        account.freezeAccount();
        assertThatThrownBy(() -> account.debit(new BigDecimal("500.00"))).isInstanceOf(IllegalArgumentException.class);
        assertThat(account.getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void transferMovesMoneyBetweenAccounts() {
        Account accA = new Account("1234567890", new BigDecimal("1000.00"));
        Account accB = new Account("0123456789", new BigDecimal("1000.00"));
        service.transfer(accA, accB, new BigDecimal("500.00"));
        assertThat(accA.getBalance()).isEqualByComparingTo("500.00");
        assertThat(accB.getBalance()).isEqualByComparingTo("1500.00");
    }

    @Test
    void failedTransferLeavesBothBalancesUnchanged() {
        Account accA = new Account("1234567890", new BigDecimal("1000.00"));
        Account accB = new Account("0123456789", new BigDecimal("1000.00"));
        accA.freezeAccount();
        assertThatThrownBy(() -> service.transfer(accA, accB, new BigDecimal("500.00"))).isInstanceOf(IllegalArgumentException.class);
        assertThat(accA.getBalance()).isEqualByComparingTo("1000.00");
        assertThat(accB.getBalance()).isEqualByComparingTo("1000.00");
    }
}
