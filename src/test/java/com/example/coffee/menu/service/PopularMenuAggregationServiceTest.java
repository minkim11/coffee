package com.example.coffee.menu.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.coffee.menu.dto.PopularMenuAggregationResult;
import com.example.coffee.menu.infrastructure.redis.PopularMenuAggregationProperties;
import com.example.coffee.menu.infrastructure.redis.PopularMenuAggregationStore;
import com.example.coffee.menu.infrastructure.redis.PopularMenuKeyGenerator;
import com.example.coffee.orderevent.dto.OrderCompletedEventPayload;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PopularMenuAggregationServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-07-16T03:00:00Z"),
            SEOUL
    );

    @Mock
    private PopularMenuAggregationStore aggregationStore;

    private PopularMenuAggregationService aggregationService;

    @BeforeEach
    void setUp() {
        aggregationService = new PopularMenuAggregationService(
                aggregationStore,
                new PopularMenuKeyGenerator(),
                new PopularMenuAggregationProperties(8, SEOUL, Duration.ofMinutes(5)),
                CLOCK
        );
    }

    @Test
    @DisplayName("Event 생성 날짜의 ZSET과 멱등성 HASH에 주문을 집계한다")
    void aggregatesOrderIntoEventDateKeys() {
        OrderCompletedEventPayload payload = payload(
                LocalDateTime.of(2026, 7, 15, 23, 59)
        );
        Instant expireAt = LocalDateTime.of(2026, 7, 23, 0, 0)
                .atZone(SEOUL)
                .toInstant();
        when(aggregationStore.aggregate(
                "popular:menu:{popular}:20260715",
                "popular:menu:{popular}:processed:20260715",
                100L,
                2L,
                expireAt
        )).thenReturn(true);

        PopularMenuAggregationResult result =
                aggregationService.aggregate(10L, payload);

        assertThat(result.status())
                .isEqualTo(PopularMenuAggregationResult.Status.AGGREGATED);
    }

    @Test
    @DisplayName("이미 처리한 orderId는 중복 결과를 반환한다")
    void returnsDuplicateForProcessedOrder() {
        OrderCompletedEventPayload payload = payload(
                LocalDateTime.of(2026, 7, 16, 10, 0)
        );
        when(aggregationStore.aggregate(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq(100L),
                org.mockito.ArgumentMatchers.eq(2L),
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(false);

        PopularMenuAggregationResult result =
                aggregationService.aggregate(10L, payload);

        assertThat(result.status())
                .isEqualTo(PopularMenuAggregationResult.Status.DUPLICATE);
    }

    @Test
    @DisplayName("보존 기간이 지난 Event는 Redis를 변경하지 않는다")
    void skipsExpiredEventWithoutCallingRedis() {
        OrderCompletedEventPayload payload = payload(
                LocalDateTime.of(2026, 7, 8, 10, 0)
        );

        PopularMenuAggregationResult result =
                aggregationService.aggregate(10L, payload);

        assertThat(result.status())
                .isEqualTo(PopularMenuAggregationResult.Status.EXPIRED);
        verify(aggregationStore, never()).aggregate(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any()
        );
    }

    @Test
    @DisplayName("허용 오차보다 미래인 Event는 잘못된 Event로 거부한다")
    void rejectsEventBeyondFutureTolerance() {
        OrderCompletedEventPayload payload = payload(
                LocalDateTime.of(2026, 7, 16, 12, 6)
        );

        assertThatThrownBy(() -> aggregationService.aggregate(10L, payload))
                .isInstanceOf(InvalidPopularMenuEventTimeException.class);

        verify(aggregationStore, never()).aggregate(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any()
        );
    }

    private OrderCompletedEventPayload payload(LocalDateTime createdAt) {
        return new OrderCompletedEventPayload(
                100L,
                1L,
                2L,
                4_500L,
                createdAt
        );
    }
}
