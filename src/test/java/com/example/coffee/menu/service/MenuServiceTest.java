package com.example.coffee.menu.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.coffee.menu.dto.MenuResponse;
import com.example.coffee.menu.entity.Menu;
import com.example.coffee.menu.repository.MenuRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MenuServiceTest {

    @Mock
    private MenuRepository menuRepository;

    @InjectMocks
    private MenuService menuService;

    @Test
    @DisplayName("판매 여부와 관계없이 모든 메뉴를 응답 DTO로 변환한다")
    void returnsAllMenusMappedToResponses() {
        Menu availableMenu = Menu.builder()
                .name("Americano")
                .price(4_000L)
                .available(true)
                .build();
        Menu unavailableMenu = Menu.builder()
                .name("Cafe Latte")
                .price(4_500L)
                .available(false)
                .build();
        when(menuRepository.findAllByOrderByIdAsc())
                .thenReturn(List.of(availableMenu, unavailableMenu));

        List<MenuResponse> result = menuService.getMenus();

        assertThat(result)
                .extracting(MenuResponse::name, MenuResponse::price, MenuResponse::available)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Americano", 4_000L, true),
                        org.assertj.core.groups.Tuple.tuple("Cafe Latte", 4_500L, false)
                );
    }

    @Test
    @DisplayName("메뉴가 없으면 빈 목록을 반환한다")
    void returnsEmptyListWhenNoMenusExist() {
        when(menuRepository.findAllByOrderByIdAsc()).thenReturn(List.of());

        List<MenuResponse> result = menuService.getMenus();

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("메뉴 ID 목록으로 이름을 한 번에 조회한다")
    void returnsMenuNamesByIds() {
        Menu first = mock(Menu.class);
        Menu second = mock(Menu.class);
        when(first.getId()).thenReturn(1L);
        when(first.getName()).thenReturn("Americano");
        when(second.getId()).thenReturn(2L);
        when(second.getName()).thenReturn("Cafe Latte");
        when(menuRepository.findAllById(Set.of(1L, 2L)))
                .thenReturn(List.of(first, second));

        Map<Long, String> result = menuService.getMenuNames(Set.of(1L, 2L));

        assertThat(result).containsExactlyInAnyOrderEntriesOf(Map.of(
                1L, "Americano",
                2L, "Cafe Latte"
        ));
    }
}
