package com.example.coffee.point.infrastructure.redis;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

class UserLockManagerTest {

    private RedissonClient redissonClient;
    private RLock lock;
    private UserLockManager lockManager;

    @BeforeEach
    void setUp() {
        redissonClient = org.mockito.Mockito.mock(RedissonClient.class);
        lock = org.mockito.Mockito.mock(RLock.class);
        lockManager = new UserLockManager(redissonClient, Duration.ofSeconds(3));
        when(redissonClient.getLock("lock:user:1")).thenReturn(lock);
    }

    @AfterEach
    void clearInterruptedStatus() {
        Thread.interrupted();
    }

    @Test
    @DisplayName("사용자 락 안에서 작업을 실행한 후 락을 해제한다")
    void executesTaskAndReleasesLock() throws InterruptedException {
        when(lock.tryLock(3_000L, MILLISECONDS)).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        String result = lockManager.executeWithLock(1L, () -> "completed");

        assertThat(result).isEqualTo("completed");
        verify(lock).unlock();
    }

    @Test
    @DisplayName("락 내부 작업에서 예외가 발생해도 락을 해제한다")
    void releasesLockWhenTaskFails() throws InterruptedException {
        when(lock.tryLock(3_000L, MILLISECONDS)).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        assertThatThrownBy(() -> lockManager.executeWithLock(1L, () -> {
            throw new IllegalStateException("failure");
        })).isInstanceOf(IllegalStateException.class);

        verify(lock).unlock();
    }

    @Test
    @DisplayName("대기 시간 안에 락을 획득하지 못하면 LOCK_TIMEOUT을 반환한다")
    void throwsLockTimeoutWhenLockIsNotAcquired() throws InterruptedException {
        when(lock.tryLock(3_000L, MILLISECONDS)).thenReturn(false);

        assertThatThrownBy(() -> lockManager.executeWithLock(1L, () -> "unused"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.LOCK_TIMEOUT));
        verify(lock, never()).unlock();
    }

    @Test
    @DisplayName("락 대기 중 Interrupt가 발생하면 상태를 복원하고 LOCK_TIMEOUT을 반환한다")
    void restoresInterruptedStatus() throws InterruptedException {
        when(lock.tryLock(3_000L, MILLISECONDS)).thenThrow(new InterruptedException());

        assertThatThrownBy(() -> lockManager.executeWithLock(1L, () -> "unused"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.LOCK_TIMEOUT));
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
        verify(lock, never()).unlock();
    }
}
