package com.example.coffee.orderevent;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.coffee.orderevent.entity.ExternalPlatformDelivery;
import com.example.coffee.orderevent.entity.ExternalPlatformDeliveryStatus;
import com.example.coffee.orderevent.repository.ExternalPlatformDeliveryRepository;
import com.example.coffee.orderevent.service.ExternalPlatformDeliveryClaim;
import com.example.coffee.orderevent.service.ExternalPlatformDeliveryInProgressException;
import com.example.coffee.orderevent.service.ExternalPlatformDeliveryStatusService;
import com.example.coffee.support.MySqlContainerConfig;
import com.example.coffee.support.RedisContainerConfig;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import({MySqlContainerConfig.class, RedisContainerConfig.class})
class ExternalPlatformDeliveryIntegrationTest {

    @Autowired
    private ExternalPlatformDeliveryStatusService statusService;
    @Autowired
    private ExternalPlatformDeliveryRepository deliveryRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void tearDown() {
        deliveryRepository.deleteAllInBatch();
    }

    @Test
    @DisplayName("전송 완료한 orderId를 다시 수신하면 외부 호출 대상에서 제외한다")
    void skipsAlreadySentOrderId() {
        assertThat(statusService.claim(100L))
                .isEqualTo(ExternalPlatformDeliveryClaim.CLAIMED);
        statusService.markSent(100L);

        ExternalPlatformDeliveryClaim duplicateClaim = statusService.claim(100L);

        ExternalPlatformDelivery delivery =
                deliveryRepository.findByOrderId(100L).orElseThrow();
        assertThat(duplicateClaim).isEqualTo(ExternalPlatformDeliveryClaim.ALREADY_SENT);
        assertThat(delivery.getStatus()).isEqualTo(ExternalPlatformDeliveryStatus.SENT);
        assertThat(delivery.getAttemptCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("외부 전송 실패 후 같은 orderId를 다시 수신하면 재선점한다")
    void reclaimsFailedOrderId() {
        statusService.claim(100L);
        statusService.markFailed(100L);

        ExternalPlatformDeliveryClaim retryClaim = statusService.claim(100L);

        ExternalPlatformDelivery delivery =
                deliveryRepository.findByOrderId(100L).orElseThrow();
        assertThat(retryClaim).isEqualTo(ExternalPlatformDeliveryClaim.CLAIMED);
        assertThat(delivery.getStatus()).isEqualTo(ExternalPlatformDeliveryStatus.PROCESSING);
        assertThat(delivery.getAttemptCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("처리 제한 시간을 지난 PROCESSING 전송은 다시 선점한다")
    void reclaimsStaleProcessingDelivery() {
        statusService.claim(100L);
        jdbcTemplate.update(
                "UPDATE external_platform_deliveries "
                        + "SET updated_at = CURRENT_TIMESTAMP(6) - INTERVAL 31 SECOND "
                        + "WHERE order_id = ?",
                100L
        );

        ExternalPlatformDeliveryClaim reclaimed = statusService.claim(100L);

        ExternalPlatformDelivery delivery =
                deliveryRepository.findByOrderId(100L).orElseThrow();
        assertThat(reclaimed).isEqualTo(ExternalPlatformDeliveryClaim.CLAIMED);
        assertThat(delivery.getStatus()).isEqualTo(ExternalPlatformDeliveryStatus.PROCESSING);
        assertThat(delivery.getAttemptCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("처리 제한 시간이 지나지 않은 PROCESSING 전송은 다시 선점하지 않는다")
    void doesNotReclaimRecentProcessingDelivery() {
        statusService.claim(100L);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> statusService.claim(100L))
                .isInstanceOf(ExternalPlatformDeliveryInProgressException.class);

        assertThat(deliveryRepository.findByOrderId(100L).orElseThrow().getAttemptCount())
                .isEqualTo(1);
    }

    @Test
    @DisplayName("여러 Thread가 같은 orderId를 선점해도 정확히 하나만 성공한다")
    void allowsOnlyOneConcurrentClaim() throws Exception {
        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startSignal = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();

        try {
            for (int index = 0; index < threadCount; index++) {
                futures.add(executor.submit(() -> {
                    startSignal.await();
                    try {
                        return statusService.claim(100L)
                                == ExternalPlatformDeliveryClaim.CLAIMED;
                    } catch (ExternalPlatformDeliveryInProgressException exception) {
                        return false;
                    }
                }));
            }
            startSignal.countDown();

            int claimedCount = 0;
            for (Future<Boolean> future : futures) {
                if (future.get(20, TimeUnit.SECONDS)) {
                    claimedCount++;
                }
            }
            assertThat(claimedCount).isEqualTo(1);
            assertThat(deliveryRepository.count()).isEqualTo(1);
        } finally {
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }
}
