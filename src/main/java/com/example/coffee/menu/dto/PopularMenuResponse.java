package com.example.coffee.menu.dto;

public record PopularMenuResponse(
        int rank,
        Long menuId,
        String name,
        long orderCount
) {
}
