package com.example.coffee.menu.infrastructure.redis;

import com.example.coffee.menu.dto.PopularMenuResponse;
import com.example.coffee.menu.dto.PopularMenuScore;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

public interface PopularMenuQueryStore {

    Optional<List<PopularMenuResponse>> findCachedResult(String cacheKey);

    List<PopularMenuScore> findTopMenus(
            String aggregateKey,
            List<String> dailyRankingKeys,
            Duration aggregateTtl
    );

    void cacheResult(
            String cacheKey,
            List<PopularMenuResponse> result,
            Duration cacheTtl
    );
}
