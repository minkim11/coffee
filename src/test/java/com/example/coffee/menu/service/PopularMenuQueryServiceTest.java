package com.example.coffee.menu.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.coffee.menu.dto.PopularMenuResponse;
import com.example.coffee.menu.dto.PopularMenuScore;
import com.example.coffee.menu.infrastructure.redis.PopularMenuKeyGenerator;
import com.example.coffee.menu.infrastructure.redis.PopularMenuQueryProperties;
import com.example.coffee.menu.infrastructure.redis.PopularMenuQueryStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PopularMenuQueryServiceTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-07-20T03:00:00Z"),
            ZoneId.of("Asia/Seoul")
    );
    private static final Duration CACHE_TTL = Duration.ofSeconds(3);
    private static final Duration AGGREGATE_TTL = Duration.ofSeconds(5);

    @Mock
    private PopularMenuQueryStore queryStore;
    @Mock
    private MenuService menuService;

    private PopularMenuQueryService queryService;

    @BeforeEach
    void setUp() {
        queryService = new PopularMenuQueryService(
                queryStore,
                new PopularMenuKeyGenerator(),
                new PopularMenuQueryProperties(CACHE_TTL, AGGREGATE_TTL),
                menuService,
                CLOCK
        );
    }

    @Test
    @DisplayName("Cache가 있으면 Redis 합산과 메뉴 이름 조회 없이 반환한다")
    void returnsCachedResultWithoutAggregation() {
        List<PopularMenuResponse> cached = List.of(
                new PopularMenuResponse(1, 2L, "Cafe Latte", 10L)
        );
        when(queryStore.findCachedResult("popular:menu:{popular}:result"))
                .thenReturn(Optional.of(cached));

        List<PopularMenuResponse> result = queryService.getPopularMenus();

        assertThat(result).isSameAs(cached);
        verify(queryStore, never()).findTopMenus(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyList(),
                org.mockito.ArgumentMatchers.any()
        );
        verify(menuService, never()).getMenuNames(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("Cache가 없으면 최근 7일 Score에 메뉴 이름과 순위를 조합한다")
    void combinesScoresWithNamesAndRanks() {
        when(queryStore.findCachedResult("popular:menu:{popular}:result"))
                .thenReturn(Optional.empty());
        when(queryStore.findTopMenus(
                org.mockito.ArgumentMatchers.eq("popular:menu:{popular}:aggregate"),
                org.mockito.ArgumentMatchers.anyList(),
                org.mockito.ArgumentMatchers.eq(AGGREGATE_TTL)
        )).thenReturn(List.of(
                new PopularMenuScore(2L, 10L),
                new PopularMenuScore(1L, 8L)
        ));
        when(menuService.getMenuNames(Set.of(1L, 2L))).thenReturn(Map.of(
                1L, "Americano",
                2L, "Cafe Latte"
        ));

        List<PopularMenuResponse> result = queryService.getPopularMenus();

        assertThat(result).containsExactly(
                new PopularMenuResponse(1, 2L, "Cafe Latte", 10L),
                new PopularMenuResponse(2, 1L, "Americano", 8L)
        );
        verify(queryStore).cacheResult(
                "popular:menu:{popular}:result",
                result,
                CACHE_TTL
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    @DisplayName("오늘을 포함한 정확히 7개 일자별 Key를 오래된 날짜부터 사용한다")
    void queriesExactlySevenDailyKeys() {
        when(queryStore.findCachedResult(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(Optional.empty());
        when(queryStore.findTopMenus(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyList(),
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(List.of());
        ArgumentCaptor<List<String>> keysCaptor = ArgumentCaptor.forClass(List.class);

        queryService.getPopularMenus();

        verify(queryStore).findTopMenus(
                org.mockito.ArgumentMatchers.anyString(),
                keysCaptor.capture(),
                org.mockito.ArgumentMatchers.any()
        );
        assertThat(keysCaptor.getValue()).containsExactly(
                "popular:menu:{popular}:20260714",
                "popular:menu:{popular}:20260715",
                "popular:menu:{popular}:20260716",
                "popular:menu:{popular}:20260717",
                "popular:menu:{popular}:20260718",
                "popular:menu:{popular}:20260719",
                "popular:menu:{popular}:20260720"
        );
    }

    @Test
    @DisplayName("MySQL에 없는 메뉴는 제외하고 남은 메뉴의 순위를 다시 부여한다")
    void excludesMissingMenusAndReassignsRanks() {
        when(queryStore.findCachedResult(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(Optional.empty());
        when(queryStore.findTopMenus(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyList(),
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(List.of(
                new PopularMenuScore(3L, 12L),
                new PopularMenuScore(2L, 10L),
                new PopularMenuScore(1L, 8L)
        ));
        when(menuService.getMenuNames(Set.of(1L, 2L, 3L))).thenReturn(Map.of(
                1L, "Americano",
                2L, "Cafe Latte"
        ));

        List<PopularMenuResponse> result = queryService.getPopularMenus();

        assertThat(result).containsExactly(
                new PopularMenuResponse(1, 2L, "Cafe Latte", 10L),
                new PopularMenuResponse(2, 1L, "Americano", 8L)
        );
    }

    @Test
    @DisplayName("합산 결과가 없으면 메뉴 조회 없이 빈 목록을 Cache한다")
    void cachesEmptyResultWithoutMenuLookup() {
        when(queryStore.findCachedResult(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(Optional.empty());
        when(queryStore.findTopMenus(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyList(),
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(List.of());

        List<PopularMenuResponse> result = queryService.getPopularMenus();

        assertThat(result).isEmpty();
        verify(menuService, never()).getMenuNames(org.mockito.ArgumentMatchers.any());
        verify(queryStore).cacheResult(
                "popular:menu:{popular}:result",
                List.of(),
                CACHE_TTL
        );
    }
}
