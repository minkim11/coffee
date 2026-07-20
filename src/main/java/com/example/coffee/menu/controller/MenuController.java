package com.example.coffee.menu.controller;

import com.example.coffee.global.response.SuccessResponse;
import com.example.coffee.menu.dto.MenuResponse;
import com.example.coffee.menu.dto.PopularMenuResponse;
import com.example.coffee.menu.service.MenuService;
import com.example.coffee.menu.service.PopularMenuQueryService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/menus")
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;
    private final PopularMenuQueryService popularMenuQueryService;

    @GetMapping
    public ResponseEntity<SuccessResponse<List<MenuResponse>>> getMenus() {
        List<MenuResponse> menus = menuService.getMenus();
        return ResponseEntity
                .status(HttpStatus.OK)
                .body(SuccessResponse.of(menus));
    }

    @GetMapping("/popular")
    public ResponseEntity<SuccessResponse<List<PopularMenuResponse>>> getPopularMenus() {
        List<PopularMenuResponse> popularMenus = popularMenuQueryService.getPopularMenus();
        return ResponseEntity
                .status(HttpStatus.OK)
                .body(SuccessResponse.of(popularMenus));
    }
}
