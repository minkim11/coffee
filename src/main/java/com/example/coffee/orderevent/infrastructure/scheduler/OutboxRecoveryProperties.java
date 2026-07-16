package com.example.coffee.orderevent.infrastructure.scheduler;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.outbox.recovery")
public record OutboxRecoveryProperties(
        Duration delay,
        int batchSize,
        int maxRetries,
        Duration pendingGracePeriod,
        Duration processingTimeout,
        Duration retryBaseDelay
) {

    public OutboxRecoveryProperties {
        requirePositive(delay, "Outbox recovery delay");
        requirePositive(pendingGracePeriod, "Outbox pending grace period");
        requirePositive(processingTimeout, "Outbox processing timeout");
        requirePositive(retryBaseDelay, "Outbox retry base delay");
        if (batchSize < 1) {
            throw new IllegalArgumentException("Outbox recovery batch size must be positive.");
        }
        if (maxRetries < 1 || maxRetries > 30) {
            throw new IllegalArgumentException("Outbox max retries must be between 1 and 30.");
        }
    }

    public Duration retryDelay(int retryCount) {
        if (retryCount < 1 || retryCount > maxRetries) {
            throw new IllegalArgumentException("Retry count is outside the configured range.");
        }
        return retryBaseDelay.multipliedBy(1L << (retryCount - 1));
    }

    private static void requirePositive(Duration duration, String fieldName) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException(fieldName + " must be positive.");
        }
    }
}
