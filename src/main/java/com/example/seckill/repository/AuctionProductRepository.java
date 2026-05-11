package com.example.seckill.repository;

import com.example.seckill.entity.AuctionProduct;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface AuctionProductRepository extends JpaRepository<AuctionProduct, Long> {

    List<AuctionProduct> findByStatusOrderByEndTimeAsc(String status);

    List<AuctionProduct> findByStatusAndEndTimeAfterOrderByEndTimeAsc(String status, Instant endTime);
}
