package com.example.coffee.orderevent.dto;

import com.example.coffee.orderevent.entity.OrderEvent;

public record OrderEventPublication(
        Long eventId,
        Long orderId,
        String payload
) {

    public static OrderEventPublication from(OrderEvent event) {
        return new OrderEventPublication(
                event.getId(),
                event.getOrder().getId(),
                event.getPayload()
        );
    }
}
