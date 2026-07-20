package com.example.coffee.menu.infrastructure.redis;

import java.time.Instant;

public interface PopularMenuAggregationStore {

    boolean aggregate(
            String rankingKey,
            String processedOrdersKey,
            Long orderId,
            Long menuId,
            Instant expireAt
    );
}
