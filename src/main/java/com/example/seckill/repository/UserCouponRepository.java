package com.example.seckill.repository;

import com.example.seckill.entity.UserCoupon;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserCouponRepository extends JpaRepository<UserCoupon, Long> {
    
    List<UserCoupon> findByUserIdAndStatusOrderByClaimedAtDesc(Long userId, String status);
    
    List<UserCoupon> findByUserIdOrderByClaimedAtDesc(Long userId);
    
    int countByUserIdAndCouponId(Long userId, Long couponId);
    
    Optional<UserCoupon> findByIdAndUserIdAndStatus(Long id, Long userId, String status);
}
