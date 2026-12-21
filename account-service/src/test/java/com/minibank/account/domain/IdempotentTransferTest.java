package com.minibank.account.domain;

import com.minibank.account.TestcontainersConfiguration;
import com.minibank.account.domain.exception.subexception.TransferReferenceConflictException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The fix of INC-001: a retried transfer with the same reference never moves money twice. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class IdempotentTransferTest {

    private static final String A = "1111111111";
    private static final String B = "2222222222";

    @Autowired AccountService service;
    @Autowired AccountRepo accounts;
    @Autowired PostedTransferRepo posted;

    @BeforeEach
    void setUp() {
        posted.deleteAll();
        accounts.deleteAll();
        accounts.save(new Account(A, new BigDecimal("1000.00")));
        accounts.save(new Account(B, new BigDecimal("1000.00")));
    }

    private BigDecimal balance(String accountNo) {
        return accounts.findById(accountNo).orElseThrow().getBalance();
    }

    @Test
    void sameReferenceTwiceMovesMoneyOnce() {
        UUID ref = UUID.randomUUID();

        service.transferInitiate(ref, A, B, new BigDecimal("300.00"));
        service.transferInitiate(ref, A, B, new BigDecimal("300.00"));   // retry after a timeout

        assertThat(balance(A)).isEqualByComparingTo("700.00");
        assertThat(balance(B)).isEqualByComparingTo("1300.00");
        assertThat(posted.count()).isEqualTo(1);
    }

    @Test
    void sameReferenceWithDifferentAmountIsRefused() {
        UUID ref = UUID.randomUUID();
        service.transferInitiate(ref, A, B, new BigDecimal("300.00"));

        assertThatThrownBy(() -> service.transferInitiate(ref, A, B, new BigDecimal("999.00")))
                .isInstanceOf(TransferReferenceConflictException.class);
        assertThat(balance(A)).isEqualByComparingTo("700.00");
    }

    @Test
    void parallelRetriesWithSameReferenceMoveMoneyOnce() throws Exception {
        UUID ref = UUID.randomUUID();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                service.transferInitiate(ref, A, B, new BigDecimal("100.00"));
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);   // all succeed: the losers see the posted row after the lock
        }
        pool.shutdown();

        assertThat(balance(A)).isEqualByComparingTo("900.00");
        assertThat(balance(B)).isEqualByComparingTo("1100.00");
    }

    @Test
    void withoutReferenceEveryCallMovesMoney() {
        service.transferInitiate(A, B, new BigDecimal("100.00"));
        service.transferInitiate(A, B, new BigDecimal("100.00"));

        assertThat(balance(A)).isEqualByComparingTo("800.00");    // why transfer-service always sends one
    }
}
