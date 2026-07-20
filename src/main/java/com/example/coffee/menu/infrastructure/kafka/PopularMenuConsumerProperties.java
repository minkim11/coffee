package com.example.coffee.menu.infrastructure.kafka;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kafka.popular-menu")
public record PopularMenuConsumerProperties(
        String groupId,
        String dltTopic,
        int maxAttempts,
        Duration retryBackoff,
        boolean autoStartup
) {

    public PopularMenuConsumerProperties {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("Kafka consumer max attempts must be at least 1.");
        }
        if (retryBackoff == null || retryBackoff.isNegative()) {
            throw new IllegalArgumentException("Kafka consumer retry backoff must not be negative.");
        }
    }
}
