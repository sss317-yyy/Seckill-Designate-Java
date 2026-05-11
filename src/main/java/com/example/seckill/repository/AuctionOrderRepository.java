package com.example.seckill.repository;

import com.example.seckill.entity.AuctionOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AuctionOrderRepository extends JpaRepository<AuctionOrder, Long> {

    List<AuctionOrder> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<AuctionOrder> findByOrderNo(String orderNo);

    Optional<AuctionOrder> findByOrderNoAndUserId(String orderNo, Long userId);
}
