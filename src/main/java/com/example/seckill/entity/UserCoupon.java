package com.example.seckill.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * 用户优惠券（领取记录）
 */
@Entity
@Table(name = "user_coupon", indexes = {
    @Index(name = "idx_user_coupon", columnList = "userId,couponId")
})
public class UserCoupon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;

    private Long couponId;

    /** 状态：UNUSED=未使用 USED=已使用 EXPIRED=已过期 */
    @Column(length = 20)
    private String status = "UNUSED";

    /** 使用时关联的订单号 */
    @Column(length = 64)
    private String usedOrderNo;

    /** 领取时间 */
    @Column(name = "claimed_at", nullable = false, updatable = false)
    private Instant claimedAt = Instant.now();

    /** 使用时间 */
    @Column(name = "used_at")
    private Instant usedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public Long getCouponId() { return couponId; }
    public void setCouponId(Long couponId) { this.couponId = couponId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getUsedOrderNo() { return usedOrderNo; }
    public void setUsedOrderNo(String usedOrderNo) { this.usedOrderNo = usedOrderNo; }
    public Instant getClaimedAt() { return claimedAt; }
    public void setClaimedAt(Instant claimedAt) { this.claimedAt = claimedAt; }
    public Instant getUsedAt() { return usedAt; }
    public void setUsedAt(Instant usedAt) { this.usedAt = usedAt; }
}
