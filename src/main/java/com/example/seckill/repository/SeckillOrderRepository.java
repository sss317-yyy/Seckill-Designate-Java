package com.example.seckill.repository;

import com.example.seckill.entity.SeckillOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SeckillOrderRepository extends JpaRepository<SeckillOrder, Long> {

    List<SeckillOrder> findByUserIdOrderByCreatedAtDesc(Long userId);

    boolean existsByUserIdAndProductIdAndPayStatusNot(Long userId, Long productId, String payStatus);

    Optional<SeckillOrder> findByOrderNo(String orderNo);

    List<SeckillOrder> findByPayStatusOrderByCreatedAtDesc(String payStatus);
}
