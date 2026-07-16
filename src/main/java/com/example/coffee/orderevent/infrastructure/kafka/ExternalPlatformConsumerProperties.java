package com.example.coffee.orderevent.infrastructure.kafka;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kafka.external-platform")
public record ExternalPlatformConsumerProperties(
        String groupId,
        String dltTopic,
        int maxAttempts,
        Duration retryBackoff,
        boolean autoStartup
) {

    public ExternalPlatformConsumerProperties {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("Kafka consumer max attempts must be at least 1.");
        }
        if (retryBackoff == null || retryBackoff.isNegative()) {
            throw new IllegalArgumentException("Kafka consumer retry backoff must not be negative.");
        }
    }
}
