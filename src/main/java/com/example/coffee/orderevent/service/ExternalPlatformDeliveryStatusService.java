package com.example.coffee.orderevent.service;

import com.example.coffee.orderevent.entity.ExternalPlatformDelivery;
import com.example.coffee.orderevent.entity.ExternalPlatformDeliveryStatus;
import com.example.coffee.orderevent.repository.ExternalPlatformDeliveryRepository;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ExternalPlatformDeliveryStatusService {

    private final ExternalPlatformDeliveryRepository deliveryRepository;
    private final ExternalPlatformDeliveryClaimTransactionService claimTransactionService;

    public ExternalPlatformDeliveryClaim claim(Long orderId) {
        LocalDateTime now = now();
        if (claimTransactionService.insertProcessingIfAbsent(orderId, now)) {
            return ExternalPlatformDeliveryClaim.CLAIMED;
        }
        if (claimTransactionService.claimFailed(orderId, now)) {
            return ExternalPlatformDeliveryClaim.CLAIMED;
        }

        if (claimTransactionService.findStatus(orderId)
                == ExternalPlatformDeliveryStatus.SENT) {
            return ExternalPlatformDeliveryClaim.ALREADY_SENT;
        }
        throw new ExternalPlatformDeliveryInProgressException(orderId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSent(Long orderId) {
        findDelivery(orderId).markSent();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(Long orderId) {
        findDelivery(orderId).markFailed();
    }

    private ExternalPlatformDelivery findDelivery(Long orderId) {
        return deliveryRepository.findByOrderId(orderId)
                .orElseThrow(() -> new IllegalStateException(
                        "External platform delivery not found. orderId=" + orderId
                ));
    }

    private LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }
}
