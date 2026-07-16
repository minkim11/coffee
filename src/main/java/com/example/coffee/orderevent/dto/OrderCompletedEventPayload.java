package com.example.coffee.orderevent.dto;

import com.example.coffee.order.entity.Order;
import java.time.LocalDateTime;

public record OrderCompletedEventPayload(
        Long orderId,
        Long userId,
        Long menuId,
        Long totalPrice,
        LocalDateTime createdAt
) {

    public static OrderCompletedEventPayload from(Order order) {
        return new OrderCompletedEventPayload(
                order.getId(),
                order.getUser().getId(),
                order.getMenu().getId(),
                order.getTotalPrice(),
                order.getCreatedAt()
        );
    }
}
