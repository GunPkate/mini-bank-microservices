package com.minibank.transfer.service;

import com.minibank.transfer.AbstractIntegrationTest;
import com.minibank.transfer.client.AccountClient;
import com.minibank.transfer.client.AccountTransferResult;
import com.minibank.transfer.repo.TransferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

@SpringBootTest
class TransferIdempotencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired TransferService service;
    @Autowired TransferRepository repository;
    @Autowired StringRedisTemplate redis;

    // Boot 2.7 style (@MockitoBean in Boot 4): no real account-service in this test
    @MockBean AccountClient accountClient;

    @BeforeEach
    void cleanUp() {
        repository.deleteAll();
        redis.getConnectionFactory().getConnection().flushAll();
        given(accountClient.transfer(any(), any(), any(), any())).willReturn(AccountTransferResult.completed());
    }

    @Test
    void sameKeyTwiceCreatesOneTransfer() {
        service.createTransfer("key-1", "1000000008", "1000000016", new BigDecimal("300.00"));
        service.createTransfer("key-1", "1000000008", "1000000016", new BigDecimal("300.00"));

        assertThat(repository.count()).isEqualTo(1);
        assertThat(redis.getExpire("idem:key-1")).isPositive();    // TTL was set
        then(accountClient).should(times(1)).transfer(any(), any(), any(), any());   // money moved once
    }

    @Test
    void sameKeyInParallelCreatesOneTransfer() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < 10; i++) {
            futures.add(pool.submit(() -> {
                try {
                    start.await();
                    service.createTransfer("key-parallel", "1000000008", "1000000016", new BigDecimal("300.00"));
                } catch (Exception expected) {
                    // RequestInProgressException for the losers is expected
                }
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(repository.count()).isEqualTo(1);       // 10 requests, exactly one transfer
    }
}