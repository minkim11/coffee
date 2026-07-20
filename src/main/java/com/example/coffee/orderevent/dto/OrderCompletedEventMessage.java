package com.example.coffee.orderevent.dto;

public record OrderCompletedEventMessage(
        Long eventId,
        OrderCompletedEventPayload payload
) {
}
