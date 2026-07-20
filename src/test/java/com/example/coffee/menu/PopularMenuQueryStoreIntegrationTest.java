package com.example.coffee.menu;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.coffee.menu.dto.PopularMenuResponse;
import com.example.coffee.menu.dto.PopularMenuScore;
import com.example.coffee.menu.infrastructure.redis.PopularMenuKeyGenerator;
import com.example.coffee.menu.infrastructure.redis.PopularMenuQueryStore;
import com.example.coffee.support.MySqlContainerConfig;
import com.example.coffee.support.RedisContainerConfig;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import({MySqlContainerConfig.class, RedisContainerConfig.class})
class PopularMenuQueryStoreIntegrationTest {

    @Autowired
    private PopularMenuQueryStore queryStore;
    @Autowired
    private PopularMenuKeyGenerator keyGenerator;
    @Autowired
    private RedissonClient redissonClient;

    @AfterEach
    void tearDown() {
        redissonClient.getKeys().deleteByPattern("popular:menu:*");
    }

    @Test
    @DisplayName("최근 7개 일자별 ZSET을 합산해 상위 3개만 반환한다")
    void returnsTopThreeFromSevenDailyRankings() {
        LocalDate today = LocalDate.of(2026, 7, 20);
        addScore(today.minusDays(6), "1", 3);
        addScore(today.minusDays(5), "1", 4);
        addScore(today, "2", 10);
        addScore(today, "3", 8);
        addScore(today, "4", 1);
        addScore(today.minusDays(7), "5", 100);

        List<PopularMenuScore> result = queryStore.findTopMenus(
                keyGenerator.aggregate(),
                dailyKeys(today),
                Duration.ofSeconds(5)
        );

        assertThat(result).containsExactly(
                new PopularMenuScore(2L, 10L),
                new PopularMenuScore(3L, 8L),
                new PopularMenuScore(1L, 7L)
        );
        assertThat(redissonClient.getScoredSortedSet(
                keyGenerator.aggregate(),
                StringCodec.INSTANCE
        ).remainTimeToLive())
                .isPositive()
                .isLessThanOrEqualTo(5_000L);
    }

    @Test
    @DisplayName("동일 Score는 Redis Member 역방향 사전순으로 반환한다")
    void ordersTiesByReverseMemberLexicographicalOrder() {
        LocalDate today = LocalDate.of(2026, 7, 20);
        addScore(today, "1", 5);
        addScore(today, "2", 5);
        addScore(today, "3", 5);

        List<PopularMenuScore> result = queryStore.findTopMenus(
                keyGenerator.aggregate(),
                dailyKeys(today),
                Duration.ofSeconds(5)
        );

        assertThat(result).extracting(PopularMenuScore::menuId)
                .containsExactly(3L, 2L, 1L);
    }

    @Test
    @DisplayName("메뉴가 3개 미만이면 존재하는 Score만 반환한다")
    void returnsAvailableScoresWhenFewerThanThreeExist() {
        LocalDate today = LocalDate.of(2026, 7, 20);
        addScore(today, "1", 5);
        addScore(today, "2", 3);

        List<PopularMenuScore> result = queryStore.findTopMenus(
                keyGenerator.aggregate(),
                dailyKeys(today),
                Duration.ofSeconds(5)
        );

        assertThat(result).hasSize(2);
    }

    @Test
    @DisplayName("최종 인기 메뉴 응답과 빈 목록을 지정한 TTL로 Cache한다")
    void cachesResultsIncludingEmptyList() {
        String cacheKey = keyGenerator.resultCache();
        List<PopularMenuResponse> result = List.of(
                new PopularMenuResponse(1, 2L, "Cafe Latte", 10L)
        );

        queryStore.cacheResult(cacheKey, result, Duration.ofSeconds(3));

        assertThat(queryStore.findCachedResult(cacheKey)).contains(result);
        assertThat(redissonClient.getBucket(cacheKey, StringCodec.INSTANCE).remainTimeToLive())
                .isPositive()
                .isLessThanOrEqualTo(3_000L);

        queryStore.cacheResult(cacheKey, List.of(), Duration.ofSeconds(3));
        assertThat(queryStore.findCachedResult(cacheKey)).contains(List.of());
    }

    @Test
    @DisplayName("손상된 Cache JSON을 삭제하고 Cache miss로 처리한다")
    void deletesCorruptedCacheAndReturnsMiss() {
        String cacheKey = keyGenerator.resultCache();
        redissonClient.getBucket(cacheKey, StringCodec.INSTANCE).set("not-json");

        assertThat(queryStore.findCachedResult(cacheKey)).isEmpty();
        assertThat(redissonClient.getBucket(cacheKey, StringCodec.INSTANCE).isExists())
                .isFalse();
    }

    @Test
    @DisplayName("Cache TTL이 지나면 Cache miss로 처리한다")
    void returnsMissAfterCacheExpires() throws InterruptedException {
        String cacheKey = keyGenerator.resultCache();
        queryStore.cacheResult(
                cacheKey,
                List.of(new PopularMenuResponse(1, 2L, "Cafe Latte", 10L)),
                Duration.ofMillis(100)
        );

        Thread.sleep(150L);

        assertThat(queryStore.findCachedResult(cacheKey)).isEmpty();
    }

    private void addScore(LocalDate date, String menuId, double score) {
        redissonClient.getScoredSortedSet(
                keyGenerator.dailyRanking(date),
                StringCodec.INSTANCE
        ).add(score, menuId);
    }

    private List<String> dailyKeys(LocalDate today) {
        return java.util.stream.IntStream.range(0, 7)
                .mapToObj(offset -> today.minusDays(6L - offset))
                .map(keyGenerator::dailyRanking)
                .toList();
    }
}
