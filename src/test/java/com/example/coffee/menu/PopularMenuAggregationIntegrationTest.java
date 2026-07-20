package com.example.coffee.menu;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.coffee.menu.infrastructure.redis.PopularMenuAggregationStore;
import com.example.coffee.menu.infrastructure.redis.PopularMenuKeyGenerator;
import com.example.coffee.support.MySqlContainerConfig;
import com.example.coffee.support.RedisContainerConfig;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.redisson.api.RMap;
import org.redisson.api.RScoredSortedSet;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import({MySqlContainerConfig.class, RedisContainerConfig.class})
class PopularMenuAggregationIntegrationTest {

    private static final String RANKING_KEY =
            "popular:menu:{popular}:20260716";
    private static final String PROCESSED_KEY =
            "popular:menu:{popular}:processed:20260716";

    @Autowired
    private PopularMenuAggregationStore aggregationStore;
    @Autowired
    private PopularMenuKeyGenerator keyGenerator;
    @Autowired
    private RedissonClient redissonClient;

    @AfterEach
    void tearDown() {
        redissonClient.getKeys().deleteByPattern("popular:menu:*");
    }

    @Test
    @DisplayName("신규 주문을 ZSET Score와 멱등성 HASH에 함께 반영한다")
    void aggregatesNewOrderIntoRankingAndProcessedHash() {
        Instant expireAt = Instant.now().plus(8, ChronoUnit.DAYS);

        boolean aggregated = aggregationStore.aggregate(
                RANKING_KEY,
                PROCESSED_KEY,
                100L,
                2L,
                expireAt
        );

        assertThat(aggregated).isTrue();
        assertThat(ranking().getScore("2")).isEqualTo(1.0);
        assertThat(processedOrders().get("100")).isEqualTo("1");
    }

    @Test
    @DisplayName("같은 orderId를 반복 처리해도 ZSET Score를 한 번만 증가시킨다")
    void aggregatesDuplicateOrderOnlyOnce() {
        Instant expireAt = Instant.now().plus(8, ChronoUnit.DAYS);

        boolean first = aggregationStore.aggregate(
                RANKING_KEY, PROCESSED_KEY, 100L, 2L, expireAt
        );
        boolean duplicate = aggregationStore.aggregate(
                RANKING_KEY, PROCESSED_KEY, 100L, 2L, expireAt
        );

        assertThat(first).isTrue();
        assertThat(duplicate).isFalse();
        assertThat(ranking().getScore("2")).isEqualTo(1.0);
    }

    @Test
    @DisplayName("같은 Event를 여러 Thread가 처리해도 정확히 한 번만 집계한다")
    void aggregatesSameEventOnceUnderConcurrency() throws Exception {
        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startSignal = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();
        Instant expireAt = Instant.now().plus(8, ChronoUnit.DAYS);

        try {
            for (int index = 0; index < threadCount; index++) {
                futures.add(executor.submit(() -> {
                    startSignal.await();
                    return aggregationStore.aggregate(
                            RANKING_KEY,
                            PROCESSED_KEY,
                            100L,
                            2L,
                            expireAt
                    );
                }));
            }
            startSignal.countDown();

            int aggregatedCount = 0;
            for (Future<Boolean> future : futures) {
                if (future.get(20, TimeUnit.SECONDS)) {
                    aggregatedCount++;
                }
            }
            assertThat(aggregatedCount).isEqualTo(1);
            assertThat(ranking().getScore("2")).isEqualTo(1.0);
        } finally {
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    @DisplayName("서로 다른 주문을 동시에 처리하면 성공 건수만큼 Score가 증가한다")
    void aggregatesDifferentOrdersUnderConcurrency() throws Exception {
        int orderCount = 20;
        ExecutorService executor = Executors.newFixedThreadPool(10);
        CountDownLatch startSignal = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();
        Instant expireAt = Instant.now().plus(8, ChronoUnit.DAYS);

        try {
            for (long orderId = 1; orderId <= orderCount; orderId++) {
                long currentOrderId = orderId;
                futures.add(executor.submit(() -> {
                    startSignal.await();
                    return aggregationStore.aggregate(
                            RANKING_KEY,
                            PROCESSED_KEY,
                            currentOrderId,
                            2L,
                            expireAt
                    );
                }));
            }
            startSignal.countDown();

            for (Future<Boolean> future : futures) {
                assertThat(future.get(20, TimeUnit.SECONDS)).isTrue();
            }
            assertThat(ranking().getScore("2")).isEqualTo((double) orderCount);
            assertThat(processedOrders()).hasSize(orderCount);
        } finally {
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    @DisplayName("ZSET과 멱등성 HASH에 같은 절대 만료 시각을 설정한다")
    void appliesSameExpirationToRankingAndProcessedHash() {
        Instant expireAt = Instant.now().plus(8, ChronoUnit.DAYS)
                .truncatedTo(ChronoUnit.SECONDS);

        aggregationStore.aggregate(
                RANKING_KEY,
                PROCESSED_KEY,
                100L,
                2L,
                expireAt
        );

        assertThat(ranking().getExpireTime())
                .isCloseTo(expireAt.toEpochMilli(), within(1_000L));
        assertThat(processedOrders().getExpireTime())
                .isCloseTo(expireAt.toEpochMilli(), within(1_000L));
    }

    @Test
    @DisplayName("인기 메뉴 관련 모든 Key는 동일한 Hash Tag를 포함한다")
    void usesSameHashTagForAllPopularMenuKeys() {
        assertThat(keyGenerator.dailyRanking(java.time.LocalDate.of(2026, 7, 16)))
                .contains("{popular}");
        assertThat(keyGenerator.dailyProcessedOrders(java.time.LocalDate.of(2026, 7, 16)))
                .contains("{popular}");
        assertThat(keyGenerator.aggregate()).contains("{popular}");
        assertThat(keyGenerator.resultCache()).contains("{popular}");
    }

    private RScoredSortedSet<String> ranking() {
        return redissonClient.getScoredSortedSet(RANKING_KEY, StringCodec.INSTANCE);
    }

    private RMap<String, String> processedOrders() {
        return redissonClient.getMap(PROCESSED_KEY, StringCodec.INSTANCE);
    }

    private org.assertj.core.data.Offset<Long> within(long value) {
        return org.assertj.core.data.Offset.offset(value);
    }
}
