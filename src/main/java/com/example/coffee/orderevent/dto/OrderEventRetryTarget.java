package com.example.coffee.orderevent.dto;

public record OrderEventRetryTarget(
        Long eventId,
        int retryCount
) {
}
