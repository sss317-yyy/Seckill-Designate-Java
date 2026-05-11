package com.example.seckill.repository;

import com.example.seckill.entity.Coupon;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface CouponRepository extends JpaRepository<Coupon, Long> {
    
    List<Coupon> findByStatusAndStartTimeBeforeAndEndTimeAfterOrderByCreatedAtDesc(
            Integer status, Instant now1, Instant now2);
    
    @Modifying
    @Query("UPDATE Coupon c SET c.usedCount = c.usedCount + 1 WHERE c.id = :id AND c.usedCount < c.totalCount")
    int incrementUsedCount(@Param("id") Long id);
}
