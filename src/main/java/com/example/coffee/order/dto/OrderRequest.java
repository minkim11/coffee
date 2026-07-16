package com.example.coffee.order.dto;

import jakarta.validation.constraints.NotNull;

public record OrderRequest(
        @NotNull Long userId,
        @NotNull Long menuId
) {
}
