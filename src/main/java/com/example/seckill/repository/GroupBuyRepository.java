package com.example.seckill.repository;

import com.example.seckill.entity.GroupBuy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface GroupBuyRepository extends JpaRepository<GroupBuy, Long> {

    List<GroupBuy> findByLeaderIdOrderByCreatedAtDesc(Long leaderId);

    List<GroupBuy> findByProductIdAndStatus(Long productId, String status);

    List<GroupBuy> findByStatusAndExpireAtBefore(String status, Instant expireAt);
}

