package com.example.coffee.orderevent.entity;

import com.example.coffee.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "external_platform_deliveries")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExternalPlatformDelivery extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExternalPlatformDeliveryStatus status;

    @Column(nullable = false)
    private int attemptCount;

    public void markSent() {
        validateProcessingStatus();
        status = ExternalPlatformDeliveryStatus.SENT;
    }

    public void markFailed() {
        validateProcessingStatus();
        status = ExternalPlatformDeliveryStatus.FAILED;
    }

    private void validateProcessingStatus() {
        if (status != ExternalPlatformDeliveryStatus.PROCESSING) {
            throw new IllegalStateException("External platform delivery must be processing.");
        }
    }
}
