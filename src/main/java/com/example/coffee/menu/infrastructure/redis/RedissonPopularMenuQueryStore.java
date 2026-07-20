package com.example.coffee.menu.infrastructure.redis;

import com.example.coffee.menu.dto.PopularMenuResponse;
import com.example.coffee.menu.dto.PopularMenuScore;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class RedissonPopularMenuQueryStore implements PopularMenuQueryStore {

    private static final int DAILY_KEY_COUNT = 7;
    private static final TypeReference<List<PopularMenuResponse>> CACHE_TYPE =
            new TypeReference<>() {
            };
    private static final String TOP_MENUS_SCRIPT = """
            redis.call('DEL', KEYS[1])
            redis.call('ZUNIONSTORE', KEYS[1], 7,
                KEYS[2], KEYS[3], KEYS[4], KEYS[5], KEYS[6], KEYS[7], KEYS[8],
                'AGGREGATE', 'SUM')
            redis.call('PEXPIRE', KEYS[1], ARGV[1])
            return redis.call('ZREVRANGE', KEYS[1], 0, 2, 'WITHSCORES')
            """;

    private final RedissonClient redissonClient;
    private final ObjectMapper objectMapper;

    @Override
    public Optional<List<PopularMenuResponse>> findCachedResult(String cacheKey) {
        RBucket<String> bucket = redissonClient.getBucket(cacheKey, StringCodec.INSTANCE);
        String cachedValue = bucket.get();
        if (cachedValue == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(cachedValue, CACHE_TYPE));
        } catch (JacksonException exception) {
            bucket.delete();
            log.warn(
                    "Popular menu cache deserialization failed. cacheKey={}, exceptionType={}",
                    cacheKey,
                    exception.getClass().getSimpleName()
            );
            return Optional.empty();
        }
    }

    @Override
    public List<PopularMenuScore> findTopMenus(
            String aggregateKey,
            List<String> dailyRankingKeys,
            Duration aggregateTtl
    ) {
        if (dailyRankingKeys.size() != DAILY_KEY_COUNT) {
            throw new IllegalArgumentException("Exactly seven daily ranking keys are required.");
        }

        List<Object> keys = new ArrayList<>(DAILY_KEY_COUNT + 1);
        keys.add(aggregateKey);
        keys.addAll(dailyRankingKeys);
        List<Object> rawResult = redissonClient.getScript(StringCodec.INSTANCE).eval(
                RScript.Mode.READ_WRITE,
                TOP_MENUS_SCRIPT,
                RScript.ReturnType.LIST,
                keys,
                Long.toString(aggregateTtl.toMillis())
        );
        return toScores(rawResult);
    }

    @Override
    public void cacheResult(
            String cacheKey,
            List<PopularMenuResponse> result,
            Duration cacheTtl
    ) {
        try {
            String value = objectMapper.writeValueAsString(result);
            redissonClient.getBucket(cacheKey, StringCodec.INSTANCE)
                    .set(value, cacheTtl);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Failed to serialize popular menu cache.", exception);
        }
    }

    private List<PopularMenuScore> toScores(List<Object> rawResult) {
        if (rawResult.size() % 2 != 0) {
            throw new IllegalStateException("Popular menu Redis result must contain pairs.");
        }

        List<PopularMenuScore> scores = new ArrayList<>(rawResult.size() / 2);
        for (int index = 0; index < rawResult.size(); index += 2) {
            Long menuId = parseMenuId(rawResult.get(index));
            long orderCount = parseOrderCount(rawResult.get(index + 1));
            scores.add(new PopularMenuScore(menuId, orderCount));
        }
        return List.copyOf(scores);
    }

    private Long parseMenuId(Object value) {
        try {
            long menuId = Long.parseLong(value.toString());
            if (menuId < 1) {
                throw new NumberFormatException("menuId must be positive");
            }
            return menuId;
        } catch (NumberFormatException exception) {
            throw new IllegalStateException("Popular menu Redis member is invalid.", exception);
        }
    }

    private long parseOrderCount(Object value) {
        try {
            double score = Double.parseDouble(value.toString());
            if (!Double.isFinite(score)
                    || score < 0
                    || score != Math.rint(score)
                    || score > Long.MAX_VALUE) {
                throw new NumberFormatException("score must be a non-negative integer");
            }
            return (long) score;
        } catch (NumberFormatException exception) {
            throw new IllegalStateException("Popular menu Redis score is invalid.", exception);
        }
    }
}
