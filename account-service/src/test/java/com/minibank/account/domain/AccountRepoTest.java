package com.minibank.account.domain;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import com.minibank.account.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

@DataJpaTest
@Import(TestcontainersConfiguration.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
public class AccountRepoTest {

    @Autowired
    AccountRepo accountRepo;

    @Test
    void saveAndLoadAccount() {
        accountRepo.save(new Account("1234567890", new BigDecimal("1000")));
        Account load = accountRepo.findById("1234567890").orElseThrow();
        assertThat(load.getAccountNo()).isEqualTo("1234567890");
        assertThat(load.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(load.getBalance()).isEqualByComparingTo("1000.00");
    }
}
