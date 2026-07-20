package com.example.coffee.menu.service;

import com.example.coffee.menu.dto.PopularMenuResponse;
import com.example.coffee.menu.dto.PopularMenuScore;
import com.example.coffee.menu.infrastructure.redis.PopularMenuKeyGenerator;
import com.example.coffee.menu.infrastructure.redis.PopularMenuQueryProperties;
import com.example.coffee.menu.infrastructure.redis.PopularMenuQueryStore;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PopularMenuQueryService {

    private static final int QUERY_DAYS = 7;

    private final PopularMenuQueryStore queryStore;
    private final PopularMenuKeyGenerator keyGenerator;
    private final PopularMenuQueryProperties properties;
    private final MenuService menuService;
    private final Clock popularMenuClock;

    public List<PopularMenuResponse> getPopularMenus() {
        String cacheKey = keyGenerator.resultCache();
        Optional<List<PopularMenuResponse>> cachedResult =
                queryStore.findCachedResult(cacheKey);
        if (cachedResult.isPresent()) {
            log.debug("Popular menu cache hit.");
            return cachedResult.get();
        }

        log.debug("Popular menu cache miss.");
        LocalDate today = LocalDate.now(popularMenuClock);
        List<String> dailyKeys = dailyRankingKeys(today);
        List<PopularMenuScore> scores = queryStore.findTopMenus(
                keyGenerator.aggregate(),
                dailyKeys,
                properties.aggregateTtl()
        );
        List<PopularMenuResponse> result = combineMenuNames(scores);
        queryStore.cacheResult(cacheKey, result, properties.cacheTtl());
        log.info(
                "Popular menu query completed. fromDate={}, toDate={}, resultCount={}",
                today.minusDays(QUERY_DAYS - 1L),
                today,
                result.size()
        );
        return result;
    }

    private List<String> dailyRankingKeys(LocalDate today) {
        return IntStream.range(0, QUERY_DAYS)
                .mapToObj(offset -> today.minusDays(QUERY_DAYS - 1L - offset))
                .map(keyGenerator::dailyRanking)
                .toList();
    }

    private List<PopularMenuResponse> combineMenuNames(List<PopularMenuScore> scores) {
        if (scores.isEmpty()) {
            return List.of();
        }

        Set<Long> menuIds = scores.stream()
                .map(PopularMenuScore::menuId)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        Map<Long, String> menuNames = menuService.getMenuNames(menuIds);
        List<PopularMenuResponse> result = new ArrayList<>(scores.size());
        for (PopularMenuScore score : scores) {
            String name = menuNames.get(score.menuId());
            if (name == null) {
                log.warn("Popular menu ID does not exist in MySQL. menuId={}", score.menuId());
                continue;
            }
            result.add(new PopularMenuResponse(
                    result.size() + 1,
                    score.menuId(),
                    name,
                    score.orderCount()
            ));
        }
        return List.copyOf(result);
    }
}
