package com.example.coffee.menu.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.coffee.menu.dto.MenuResponse;
import com.example.coffee.menu.service.MenuService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class MenuControllerTest {

    private MenuService menuService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        menuService = mock(MenuService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new MenuController(menuService))
                .build();
    }

    @Test
    @DisplayName("메뉴 목록을 공통 성공 응답으로 반환한다")
    void returnsMenusInCommonSuccessResponse() throws Exception {
        when(menuService.getMenus()).thenReturn(List.of(
                new MenuResponse(1L, "Americano", 4_000L, true),
                new MenuResponse(2L, "Cafe Latte", 4_500L, false)
        ));

        mockMvc.perform(get("/api/menus"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].menuId").value(1))
                .andExpect(jsonPath("$.data[0].name").value("Americano"))
                .andExpect(jsonPath("$.data[0].price").value(4_000))
                .andExpect(jsonPath("$.data[0].available").value(true))
                .andExpect(jsonPath("$.data[1].available").value(false))
                .andExpect(jsonPath("$.error").doesNotExist())
                .andExpect(jsonPath("$.data[0].createdAt").doesNotExist())
                .andExpect(jsonPath("$.data[0].updatedAt").doesNotExist());
    }

    @Test
    @DisplayName("메뉴가 없으면 공통 성공 응답의 data에 빈 배열을 반환한다")
    void returnsEmptyArrayWhenNoMenusExist() throws Exception {
        when(menuService.getMenus()).thenReturn(List.of());

        mockMvc.perform(get("/api/menus"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data").isEmpty());
    }
}
