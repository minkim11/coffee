package com.example.coffee.orderevent.dto;

public record KafkaPublishResult(
        int partition,
        long offset
) {
}
