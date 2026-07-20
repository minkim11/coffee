package com.example.coffee.orderevent.infrastructure.http;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.external-platform")
public record ExternalPlatformClientProperties(
        String baseUrl,
        String orderCompletedPath,
        Duration connectTimeout,
        Duration readTimeout,
        Duration processingTimeout
) {

    public ExternalPlatformClientProperties {
        requirePositive(connectTimeout, "External platform connect timeout");
        requirePositive(readTimeout, "External platform read timeout");
        requirePositive(processingTimeout, "External platform processing timeout");
        if (processingTimeout.compareTo(connectTimeout.plus(readTimeout)) <= 0) {
            throw new IllegalArgumentException(
                    "External platform processing timeout must exceed HTTP timeouts."
            );
        }
    }

    private static void requirePositive(Duration duration, String fieldName) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException(fieldName + " must be positive.");
        }
    }
}
