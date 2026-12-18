package com.minibank.account.domain;

import com.minibank.account.TestcontainersConfiguration;
import com.minibank.account.domain.exception.subexception.InsufficientFundsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
public class AccountConcurrencyTest {
    private static final String ACC_A = "1111111111";
    private static final String ACC_B = "2222222222";

    @Autowired
    AccountService accountService;
    @Autowired
    AccountRepo accountRepo;

    @BeforeEach
    void cleanUp() {
        accountRepo.deleteAll();
    }

    private List<Throwable> runConcurrently(List<Runnable> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Throwable> failures = Collections.synchronizedList(new ArrayList<>());
        List<Future<?>> futures = new ArrayList<>();

        for (Runnable task : tasks) {
            futures.add(pool.submit(() -> {
                        try {
                            startGate.await();
                            task.run();
                        } catch (Throwable t) {
                            failures.add(t);
                        }
                    })
            );
        }

        pool.shutdown();
        startGate.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }

        return failures;
    }

    public BigDecimal balanceOf(String accNo){
        return accountRepo.findById(accNo).orElseThrow().getBalance();
    }

    @Test
    public void concurrentTransferCanNotOverDraw() throws Exception {
        Account accA = new Account(ACC_A, new BigDecimal("1000.00"));
        Account accB = new Account(ACC_B, new BigDecimal("1000.00"));
        accountRepo.save(accA);
        accountRepo.save(accB);

        List<Throwable> failures = runConcurrently(List.of(
                () -> accountService.transferInitiate(accA.getAccountNo(), accB.getAccountNo(), new BigDecimal("700.00")),
                () -> accountService.transferInitiate(accA.getAccountNo(), accB.getAccountNo(), new BigDecimal("700.00")),
                () -> accountService.transferInitiate(accA.getAccountNo(), accB.getAccountNo(), new BigDecimal("700.00"))
                )
        );

        assertThat(failures).hasSize(2)
                .allMatch(t -> t instanceof InsufficientFundsException);
        assertThat(balanceOf(accA.getAccountNo())).isEqualByComparingTo("300.00");
        assertThat(balanceOf(accB.getAccountNo())).isEqualByComparingTo("1700.00");
    }

    @Test
    void oppositeTransferAtSameTimeDoNotDeadlock() throws Exception{
        Account accA = new Account(ACC_A, new BigDecimal("10000.00"));
        Account accB = new Account(ACC_B, new BigDecimal("10000.00"));
        accountRepo.saveAll(List.of(accA,accB));
        List<Runnable> tasks = new ArrayList<>();
        for(int i =0; i < 20; i++ ){
            tasks.add( ()->accountService.transferInitiate(accA.getAccountNo(), accB.getAccountNo(), new BigDecimal("100")) );
            tasks.add( ()->accountService.transferInitiate(accB.getAccountNo(), accA.getAccountNo(), new BigDecimal("100")) );
        }

        List<Throwable> failures = runConcurrently(tasks);
        assertThat(failures).isEmpty();
        assertThat(balanceOf(accA.getAccountNo())).isEqualByComparingTo("10000.00");
        assertThat(balanceOf(accB.getAccountNo())).isEqualByComparingTo("10000.00");
    }

    @Test
    void parallelAccountOpeningGivesUniqueValidNumbers() throws Exception {
        Set<String> numbers = ConcurrentHashMap.newKeySet();

        List<Runnable> tasks = IntStream.range(0, 20)
                .mapToObj(i -> (Runnable) () -> numbers.add(
                        accountService.openAccount("cust-" + i, AccountType.SAVINGS, new BigDecimal("500.00"))
                                .getAccountNo()))
                .toList();

        assertThat(runConcurrently(tasks)).isEmpty();
        assertThat(numbers)
                .hasSize(20)                                          // no duplicates
                .allMatch(LuhnAccountNumberGenerator::isValid);       // every number has a correct check digit
    }
}