package com.example.coffee.menu.infrastructure.redis;

import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RedissonPopularMenuAggregationStore implements PopularMenuAggregationStore {

    private static final String AGGREGATE_SCRIPT = """
            if redis.call('HEXISTS', KEYS[2], ARGV[1]) == 1 then
                return 0
            end

            redis.call('HSET', KEYS[2], ARGV[1], '1')
            redis.call('ZINCRBY', KEYS[1], 1, ARGV[2])
            redis.call('PEXPIREAT', KEYS[1], ARGV[3])
            redis.call('PEXPIREAT', KEYS[2], ARGV[3])
            return 1
            """;

    private final RedissonClient redissonClient;

    @Override
    public boolean aggregate(
            String rankingKey,
            String processedOrdersKey,
            Long orderId,
            Long menuId,
            Instant expireAt
    ) {
        Long result = redissonClient.getScript(StringCodec.INSTANCE).eval(
                RScript.Mode.READ_WRITE,
                AGGREGATE_SCRIPT,
                RScript.ReturnType.LONG,
                List.of(rankingKey, processedOrdersKey),
                orderId.toString(),
                menuId.toString(),
                Long.toString(expireAt.toEpochMilli())
        );
        return result == 1L;
    }
}
