package com.minibank.transfer;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class TransferServiceApplicationTests extends AbstractIntegrationTest {

    @Test
    void contextLoads() {
        // Starts the full app against Postgres + Redis containers; Flyway applies V1
    }
}
