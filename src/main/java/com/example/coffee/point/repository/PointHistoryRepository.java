package com.example.coffee.point.repository;

import com.example.coffee.point.entity.PointHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PointHistoryRepository extends JpaRepository<PointHistory, Long> {

    List<PointHistory> findAllByUserIdOrderByIdAsc(Long userId);

    long countByUserId(Long userId);
}
