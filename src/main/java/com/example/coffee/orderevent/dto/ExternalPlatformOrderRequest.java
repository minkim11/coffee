package com.example.coffee.orderevent.dto;

public record ExternalPlatformOrderRequest(
        Long userId,
        Long menuId,
        Long totalPrice
) {

    public static ExternalPlatformOrderRequest from(OrderCompletedEventPayload payload) {
        return new ExternalPlatformOrderRequest(
                payload.userId(),
                payload.menuId(),
                payload.totalPrice()
        );
    }
}
