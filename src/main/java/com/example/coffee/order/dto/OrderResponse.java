package com.example.coffee.order.dto;

import com.example.coffee.order.entity.Order;
import java.time.LocalDateTime;

public record OrderResponse(
        Long orderId,
        Long userId,
        Long menuId,
        String menuName,
        Long totalPrice,
        Long balance,
        LocalDateTime createdAt
) {

    public static OrderResponse from(Order order, Long balance) {
        return new OrderResponse(
                order.getId(),
                order.getUser().getId(),
                order.getMenu().getId(),
                order.getMenu().getName(),
                order.getTotalPrice(),
                balance,
                order.getCreatedAt()
        );
    }
}
