package com.example.coffee.orderevent.service;

import com.example.coffee.orderevent.entity.ExternalPlatformDelivery;
import com.example.coffee.orderevent.entity.ExternalPlatformDeliveryStatus;
import com.example.coffee.orderevent.repository.ExternalPlatformDeliveryRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ExternalPlatformDeliveryClaimTransactionService {

    private final ExternalPlatformDeliveryRepository deliveryRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean insertProcessingIfAbsent(Long orderId, LocalDateTime now) {
        return deliveryRepository.insertProcessingIfAbsent(orderId, now) == 1;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean claimFailed(Long orderId, LocalDateTime now) {
        return deliveryRepository.claimFailed(
                orderId,
                ExternalPlatformDeliveryStatus.FAILED,
                ExternalPlatformDeliveryStatus.PROCESSING,
                now
        ) == 1;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean claimStaleProcessing(
            Long orderId,
            LocalDateTime processingThreshold,
            LocalDateTime now
    ) {
        return deliveryRepository.claimStaleProcessing(
                orderId,
                ExternalPlatformDeliveryStatus.PROCESSING,
                processingThreshold,
                now
        ) == 1;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public ExternalPlatformDeliveryStatus findStatus(Long orderId) {
        return deliveryRepository.findByOrderId(orderId)
                .map(ExternalPlatformDelivery::getStatus)
                .orElseThrow(() -> new IllegalStateException(
                        "External platform delivery not found. orderId=" + orderId
                ));
    }
}
