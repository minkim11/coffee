package com.example.coffee.menu.dto;

import com.example.coffee.menu.entity.Menu;

public record MenuResponse(
        Long menuId,
        String name,
        Long price,
        boolean available
) {

    public static MenuResponse from(Menu menu) {
        return new MenuResponse(
                menu.getId(),
                menu.getName(),
                menu.getPrice(),
                menu.isAvailable()
        );
    }
}
