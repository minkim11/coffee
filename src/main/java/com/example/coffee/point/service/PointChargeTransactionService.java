package com.example.coffee.point.service;

import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import com.example.coffee.point.dto.PointChargeResponse;
import com.example.coffee.point.entity.PointHistory;
import com.example.coffee.point.repository.PointHistoryRepository;
import com.example.coffee.user.entity.User;
import com.example.coffee.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PointChargeTransactionService {

    private final UserRepository userRepository;
    private final PointHistoryRepository pointHistoryRepository;

    @Transactional
    public PointChargeResponse charge(Long userId, Long amount) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));

        user.charge(amount);
        pointHistoryRepository.save(PointHistory.charge(user, amount));

        return new PointChargeResponse(user.getId(), amount, user.getPoint());
    }
}
