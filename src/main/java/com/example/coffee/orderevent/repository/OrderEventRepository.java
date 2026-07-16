package com.example.coffee.orderevent.repository;

import com.example.coffee.orderevent.entity.OrderEvent;
import java.util.Optional;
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
              AND status IN ('PENDING', 'FAILED')
            """, nativeQuery = true)
    int claimForPublication(@Param("eventId") Long eventId);

    @EntityGraph(attributePaths = "order")
    Optional<OrderEvent> findById(Long id);
}
