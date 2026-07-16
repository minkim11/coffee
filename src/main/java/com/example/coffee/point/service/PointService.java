package com.example.coffee.point.service;

import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import com.example.coffee.point.dto.PointChargeRequest;
import com.example.coffee.point.dto.PointChargeResponse;
import com.example.coffee.point.infrastructure.redis.UserLockManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PointService {

    private final UserLockManager userLockManager;
    private final PointChargeTransactionService transactionService;

    public PointChargeResponse charge(PointChargeRequest request) {
        validateChargeAmount(request.amount());
        return userLockManager.executeWithLock(
                request.userId(),
                () -> transactionService.charge(request.userId(), request.amount())
        );
    }

    private void validateChargeAmount(Long amount) {
        if (amount == null || amount <= 0) {
            throw new BusinessException(ErrorCode.INVALID_CHARGE_AMOUNT);
        }
    }
}
