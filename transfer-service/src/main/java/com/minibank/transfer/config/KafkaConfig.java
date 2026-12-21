package com.minibank.transfer.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {

    /** Created on startup if missing (KafkaAdmin). 3 partitions: consumers can scale to 3 instances. */
    @Bean
    public NewTopic transferEventsTopic(@Value("${minibank.kafka.topics.transfer-events}") String name,
                                        @Value("${minibank.kafka.partitions:3}") int partitions,
                                        @Value("${minibank.kafka.replicas:1}") int replicas) {
        return TopicBuilder.name(name).partitions(partitions).replicas(replicas).build();
    }
}
