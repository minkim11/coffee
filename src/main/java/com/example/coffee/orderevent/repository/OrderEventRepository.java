package com.example.coffee.orderevent.repository;

import com.example.coffee.orderevent.entity.OrderEvent;
import com.example.coffee.orderevent.dto.OrderEventRetryTarget;
import com.example.coffee.orderevent.entity.OrderEventStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderEventRepository extends JpaRepository<OrderEvent, Long> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE order_events
            SET status = 'PROCESSING', updated_at = CURRENT_TIMESTAMP(6)
            WHERE id = :eventId
              AND retry_count < :maxRetries
              AND (
                   status = 'PENDING'
                   OR (
                        status = 'FAILED'
                        AND next_retry_at IS NOT NULL
                        AND next_retry_at <= :now
                   )
              )
            """, nativeQuery = true)
    int claimForPublication(
            @Param("eventId") Long eventId,
            @Param("maxRetries") int maxRetries,
            @Param("now") LocalDateTime now
    );

    @EntityGraph(attributePaths = "order")
    Optional<OrderEvent> findById(Long id);

    @Query("""
            SELECT event.id
            FROM OrderEvent event
            WHERE event.retryCount < :maxRetries
              AND (
                   (event.status = :pendingStatus AND event.createdAt <= :pendingThreshold)
                   OR (
                        event.status = :failedStatus
                        AND event.nextRetryAt IS NOT NULL
                        AND event.nextRetryAt <= :now
                   )
              )
            ORDER BY event.createdAt ASC, event.id ASC
            """)
    List<Long> findRecoveryCandidateIds(
            @Param("pendingStatus") OrderEventStatus pendingStatus,
            @Param("failedStatus") OrderEventStatus failedStatus,
            @Param("pendingThreshold") LocalDateTime pendingThreshold,
            @Param("now") LocalDateTime now,
            @Param("maxRetries") int maxRetries,
            Pageable pageable
    );

    @Query("""
            SELECT new com.example.coffee.orderevent.dto.OrderEventRetryTarget(
                event.id,
                event.retryCount
            )
            FROM OrderEvent event
            WHERE event.status = :processingStatus
              AND event.updatedAt < :processingThreshold
              AND event.retryCount < :maxRetries
            ORDER BY event.updatedAt ASC, event.id ASC
            """)
    List<OrderEventRetryTarget> findStaleProcessingTargets(
            @Param("processingStatus") OrderEventStatus processingStatus,
            @Param("processingThreshold") LocalDateTime processingThreshold,
            @Param("maxRetries") int maxRetries,
            Pageable pageable
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE OrderEvent event
            SET event.status = :failedStatus,
                event.retryCount = event.retryCount + 1,
                event.nextRetryAt = :nextRetryAt,
                event.updatedAt = :now
            WHERE event.id = :eventId
              AND event.status = :processingStatus
              AND event.updatedAt < :processingThreshold
              AND event.retryCount = :expectedRetryCount
              AND event.retryCount < :maxRetries
            """)
    int recoverStaleProcessing(
            @Param("eventId") Long eventId,
            @Param("expectedRetryCount") int expectedRetryCount,
            @Param("nextRetryAt") LocalDateTime nextRetryAt,
            @Param("processingThreshold") LocalDateTime processingThreshold,
            @Param("now") LocalDateTime now,
            @Param("maxRetries") int maxRetries,
            @Param("processingStatus") OrderEventStatus processingStatus,
            @Param("failedStatus") OrderEventStatus failedStatus
    );
}
