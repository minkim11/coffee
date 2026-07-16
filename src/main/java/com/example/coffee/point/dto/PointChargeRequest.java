package com.example.coffee.point.dto;

import jakarta.validation.constraints.NotNull;

public record PointChargeRequest(
        @NotNull Long userId,
        @NotNull Long amount
) {
}
