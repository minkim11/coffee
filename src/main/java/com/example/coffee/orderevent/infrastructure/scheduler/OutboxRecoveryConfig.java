package com.example.coffee.orderevent.infrastructure.scheduler;

import com.example.coffee.orderevent.infrastructure.kafka.KafkaOrderEventProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(OutboxRecoveryProperties.class)
public class OutboxRecoveryConfig {

    public OutboxRecoveryConfig(
            OutboxRecoveryProperties recoveryProperties,
            KafkaOrderEventProperties kafkaProperties
    ) {
        if (recoveryProperties.processingTimeout()
                .compareTo(kafkaProperties.publishTimeout()) <= 0) {
            throw new IllegalArgumentException(
                    "Outbox processing timeout must be greater than Kafka publish timeout."
            );
        }
    }
}
