package com.example.coffee.orderevent.repository;

import com.example.coffee.orderevent.entity.ExternalPlatformDelivery;
import com.example.coffee.orderevent.entity.ExternalPlatformDeliveryStatus;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExternalPlatformDeliveryRepository
        extends JpaRepository<ExternalPlatformDelivery, Long> {

    Optional<ExternalPlatformDelivery> findByOrderId(Long orderId);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT IGNORE INTO external_platform_deliveries (
                order_id,
                status,
                attempt_count,
                created_at,
                updated_at
            )
            VALUES (
                :orderId,
                'PROCESSING',
                1,
                :now,
                :now
            )
            """, nativeQuery = true)
    int insertProcessingIfAbsent(
            @Param("orderId") Long orderId,
            @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE ExternalPlatformDelivery delivery
            SET delivery.status = :processingStatus,
                delivery.attemptCount = delivery.attemptCount + 1,
                delivery.updatedAt = :now
            WHERE delivery.orderId = :orderId
              AND delivery.status = :failedStatus
            """)
    int claimFailed(
            @Param("orderId") Long orderId,
            @Param("failedStatus") ExternalPlatformDeliveryStatus failedStatus,
            @Param("processingStatus") ExternalPlatformDeliveryStatus processingStatus,
            @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE ExternalPlatformDelivery delivery
            SET delivery.attemptCount = delivery.attemptCount + 1,
                delivery.updatedAt = :now
            WHERE delivery.orderId = :orderId
              AND delivery.status = :processingStatus
              AND delivery.updatedAt < :processingThreshold
            """)
    int claimStaleProcessing(
            @Param("orderId") Long orderId,
            @Param("processingStatus") ExternalPlatformDeliveryStatus processingStatus,
            @Param("processingThreshold") LocalDateTime processingThreshold,
            @Param("now") LocalDateTime now
    );
}
