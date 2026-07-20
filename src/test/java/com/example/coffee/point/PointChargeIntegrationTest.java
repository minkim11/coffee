package com.example.coffee.point;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.coffee.point.dto.PointChargeRequest;
import com.example.coffee.point.dto.PointChargeResponse;
import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import com.example.coffee.point.entity.PointHistory;
import com.example.coffee.point.entity.PointHistoryType;
import com.example.coffee.point.repository.PointHistoryRepository;
import com.example.coffee.point.service.PointService;
import com.example.coffee.support.MySqlContainerConfig;
import com.example.coffee.support.RedisContainerConfig;
import com.example.coffee.user.entity.User;
import com.example.coffee.user.repository.UserRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import({MySqlContainerConfig.class, RedisContainerConfig.class})
class PointChargeIntegrationTest {

    @Autowired
    private PointService pointService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PointHistoryRepository pointHistoryRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        pointHistoryRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @AfterEach
    void tearDown() {
        pointHistoryRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    @DisplayName("동시에 10번 충전해도 잔액 증가와 이력이 모두 정확하게 저장된다")
    void chargesPointConcurrentlyWithoutLostUpdate() throws Exception {
        User user = userRepository.saveAndFlush(User.builder()
                .nickname("concurrent-user")
                .point(0L)
                .build());
        int requestCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(requestCount);
        CountDownLatch startSignal = new CountDownLatch(1);
        List<Future<PointChargeResponse>> futures = new ArrayList<>();

        try {
            for (int index = 0; index < requestCount; index++) {
                futures.add(executor.submit(() -> {
                    startSignal.await();
                    return pointService.charge(new PointChargeRequest(user.getId(), 1_000L));
                }));
            }

            startSignal.countDown();
            for (Future<PointChargeResponse> future : futures) {
                future.get(20, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }

        User chargedUser = userRepository.findById(user.getId()).orElseThrow();
        List<PointHistory> histories = pointHistoryRepository.findAll().stream()
                .sorted(Comparator.comparing(PointHistory::getId))
                .toList();

        assertThat(chargedUser.getPoint()).isEqualTo(10_000L);
        assertThat(histories).hasSize(requestCount);
        assertThat(histories).extracting(PointHistory::getType)
                .containsOnly(PointHistoryType.CHARGE);
        assertThat(histories).extracting(PointHistory::getAmount)
                .containsOnly(1_000L);
        assertThat(histories).extracting(PointHistory::getBalanceAfter)
                .containsExactly(
                        1_000L, 2_000L, 3_000L, 4_000L, 5_000L,
                        6_000L, 7_000L, 8_000L, 9_000L, 10_000L
                );
    }

    @Test
    @DisplayName("트랜잭션 중 숫자 범위를 초과하면 잔액과 충전 이력을 저장하지 않는다")
    void rollsBackWhenChargeOverflows() {
        User user = userRepository.saveAndFlush(User.builder()
                .nickname("overflow-user")
                .point(Long.MAX_VALUE)
                .build());

        assertThatThrownBy(() ->
                pointService.charge(new PointChargeRequest(user.getId(), 1L)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.INVALID_CHARGE_AMOUNT));

        User unchangedUser = userRepository.findById(user.getId()).orElseThrow();
        assertThat(unchangedUser.getPoint()).isEqualTo(Long.MAX_VALUE);
        assertThat(pointHistoryRepository.count()).isZero();
    }

    @Test
    @DisplayName("이전에 조회한 사용자로 저장하면 낙관적 락 충돌이 발생한다")
    void rejectsStaleUserUpdateWithOptimisticLock() {
        User staleUser = userRepository.saveAndFlush(User.builder()
                .nickname("optimistic-user")
                .point(1_000L)
                .build());
        jdbcTemplate.update(
                "UPDATE users SET point = ?, version = version + 1 WHERE id = ?",
                2_000L,
                staleUser.getId()
        );
        staleUser.charge(500L);

        assertThatThrownBy(() -> userRepository.saveAndFlush(staleUser))
                .isInstanceOf(OptimisticLockingFailureException.class);

        assertThat(userRepository.findById(staleUser.getId()).orElseThrow().getPoint())
                .isEqualTo(2_000L);
    }

    @Test
    @DisplayName("0 이하 금액을 충전하면 잔액과 충전 이력을 변경하지 않는다")
    void changesNothingWhenChargeAmountIsNotPositive() {
        User user = userRepository.saveAndFlush(User.builder()
                .nickname("invalid-amount-user")
                .point(1_000L)
                .build());

        assertThatThrownBy(() ->
                pointService.charge(new PointChargeRequest(user.getId(), 0L)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.INVALID_CHARGE_AMOUNT));

        assertThat(userRepository.findById(user.getId()).orElseThrow().getPoint())
                .isEqualTo(1_000L);
        assertThat(pointHistoryRepository.count()).isZero();
    }

    @Test
    @DisplayName("존재하지 않는 사용자를 충전하면 충전 이력을 생성하지 않는다")
    void createsNoHistoryWhenUserDoesNotExist() {
        assertThatThrownBy(() ->
                pointService.charge(new PointChargeRequest(Long.MAX_VALUE, 1_000L)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_FOUND));

        assertThat(userRepository.count()).isZero();
        assertThat(pointHistoryRepository.count()).isZero();
    }
}
