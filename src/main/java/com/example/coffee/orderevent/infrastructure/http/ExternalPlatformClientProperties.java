package com.example.coffee.orderevent.infrastructure.http;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.external-platform")
public record ExternalPlatformClientProperties(
        String baseUrl,
        String orderCompletedPath,
        Duration connectTimeout,
        Duration readTimeout
) {
}
