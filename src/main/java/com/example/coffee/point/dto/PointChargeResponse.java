package com.example.coffee.point.dto;

public record PointChargeResponse(
        Long userId,
        Long chargedAmount,
        Long balance
) {
}
