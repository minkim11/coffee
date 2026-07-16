package com.example.coffee.point.infrastructure.redis;

import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class UserLockManager {

    private static final String USER_LOCK_KEY_PREFIX = "lock:user:";

    private final RedissonClient redissonClient;
    private final Duration waitTime;

    public UserLockManager(
            RedissonClient redissonClient,
            @Value("${app.lock.wait-time:3s}") Duration waitTime
    ) {
        this.redissonClient = redissonClient;
        this.waitTime = waitTime;
    }

    public <T> T executeWithLock(Long userId, Supplier<T> task) {
        RLock lock = redissonClient.getLock(USER_LOCK_KEY_PREFIX + userId);
        boolean acquired = false;

        try {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Thread was interrupted before acquiring the lock.");
            }
            acquired = lock.tryLock(waitTime.toMillis(), TimeUnit.MILLISECONDS);
            if (!acquired) {
                throw new BusinessException(ErrorCode.LOCK_TIMEOUT);
            }
            return task.get();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.LOCK_TIMEOUT);
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
