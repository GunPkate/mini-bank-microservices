package com.minibank.notification;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import({PostgresTestConfig.class, KafkaTestConfig.class})
class NotificationServiceApplicationTests {

    @Test
    void contextLoads() {
        // Flyway V1 applied, listener container started against the Kafka container
    }
}
