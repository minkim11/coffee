package com.example.coffee.menu.service;

import com.example.coffee.menu.dto.PopularMenuAggregationResult;
import com.example.coffee.menu.infrastructure.redis.PopularMenuAggregationProperties;
import com.example.coffee.menu.infrastructure.redis.PopularMenuAggregationStore;
import com.example.coffee.menu.infrastructure.redis.PopularMenuKeyGenerator;
import com.example.coffee.orderevent.dto.OrderCompletedEventPayload;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PopularMenuAggregationService {

    private final PopularMenuAggregationStore aggregationStore;
    private final PopularMenuKeyGenerator keyGenerator;
    private final PopularMenuAggregationProperties properties;
    private final Clock popularMenuClock;

    public PopularMenuAggregationResult aggregate(
            Long eventId,
            OrderCompletedEventPayload payload
    ) {
        validateEventTime(payload.createdAt());
        LocalDate aggregationDate = payload.createdAt().toLocalDate();
        Instant expireAt = aggregationDate
                .plusDays(properties.retentionDays())
                .atStartOfDay(properties.timeZone())
                .toInstant();

        if (!expireAt.isAfter(popularMenuClock.instant())) {
            log.info(
                    "Popular menu aggregation skipped because event expired. "
                            + "eventId={}, orderId={}, aggregationDate={}",
                    eventId,
                    payload.orderId(),
                    aggregationDate
            );
            return PopularMenuAggregationResult.expired();
        }

        boolean aggregated = aggregationStore.aggregate(
                keyGenerator.dailyRanking(aggregationDate),
                keyGenerator.dailyProcessedOrders(aggregationDate),
                payload.orderId(),
                payload.menuId(),
                expireAt
        );
        if (aggregated) {
            log.info(
                    "Popular menu aggregation succeeded. "
                            + "eventId={}, orderId={}, menuId={}, aggregationDate={}",
                    eventId,
                    payload.orderId(),
                    payload.menuId(),
                    aggregationDate
            );
            return PopularMenuAggregationResult.aggregated();
        }

        log.info(
                "Popular menu aggregation skipped duplicate. "
                        + "eventId={}, orderId={}, aggregationDate={}",
                eventId,
                payload.orderId(),
                aggregationDate
        );
        return PopularMenuAggregationResult.duplicate();
    }

    private void validateEventTime(LocalDateTime createdAt) {
        LocalDateTime latestAllowedTime = LocalDateTime.now(popularMenuClock)
                .plus(properties.futureTolerance());
        if (createdAt.isAfter(latestAllowedTime)) {
            throw new InvalidPopularMenuEventTimeException(
                    "Order completed event createdAt exceeds the future tolerance."
            );
        }
    }
}
