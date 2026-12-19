package com.minibank.transfer.repo;

import com.minibank.transfer.AbstractIntegrationTest;
import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.domain.TransferStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class TransferRepositoryTest extends AbstractIntegrationTest {

    @Autowired
    TransferRepository repository;

    @BeforeEach
    void cleanUp() {
        repository.deleteAll();
    }

    @Test
    void savesAndFindsByIdempotencyKey() {
        Transfer saved = repository.save(Transfer.initiate(
                "key-001", "1000000008", "1000000016", new BigDecimal("300.00"), Clock.systemUTC()));

        Transfer found = repository.findByIdempotencyKey("key-001").orElseThrow();

        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(found.getStatus()).isEqualTo(TransferStatus.PENDING);
        assertThat(found.getAmount()).isEqualByComparingTo("300.00");
    }
}