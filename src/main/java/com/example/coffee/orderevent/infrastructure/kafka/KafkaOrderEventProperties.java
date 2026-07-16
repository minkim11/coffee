package com.example.coffee.orderevent.infrastructure.kafka;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kafka.order-event")
public record KafkaOrderEventProperties(
        String topic,
        Duration publishTimeout
) {
}
