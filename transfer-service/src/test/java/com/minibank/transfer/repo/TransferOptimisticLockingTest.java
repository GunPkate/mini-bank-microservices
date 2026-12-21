package com.minibank.transfer.repo;

import com.minibank.transfer.AbstractIntegrationTest;
import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.domain.TransferStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Two reconciler instances resolve the same UNKNOWN transfer: the second write must lose, not overwrite. */
@SpringBootTest(properties = "reconciliation.enabled=false")
class TransferOptimisticLockingTest extends AbstractIntegrationTest {

    @Autowired TransferRepository repository;

    @Test
    void staleCopyCannotOverwriteANewerVersion() {
        Clock clock = Clock.systemUTC();
        Transfer t = Transfer.initiate(UUID.randomUUID().toString(), "1000000008", "1000000016",
                new BigDecimal("300.00"), clock);
        t.markUnknown(clock);
        UUID id = repository.save(t).getId();

        Transfer instanceA = repository.findById(id).orElseThrow();   // both read version 0
        Transfer instanceB = repository.findById(id).orElseThrow();

        instanceA.markCompleted(clock);
        repository.save(instanceA);                                    // version 0 -> 1

        instanceB.markFailed("INSUFFICIENT_FUNDS", clock);
        assertThatThrownBy(() -> repository.save(instanceB))           // UPDATE ... WHERE version = 0 -> 0 rows
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        assertThat(repository.findById(id).orElseThrow().getStatus()).isEqualTo(TransferStatus.COMPLETED);
    }
}
