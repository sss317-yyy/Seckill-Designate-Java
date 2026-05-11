package com.example.seckill.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * 秒杀订单表。订单号使用雪花算法；乐观锁通过 version 实现。
 * 分表模拟：可按 user_id % 2 路由到 t_order_0 / t_order_1（本实现用单表 t_order 保证可运行）。
 */
@Entity
@Table(name = "t_order", indexes = {
    @Index(columnList = "user_id"),
    @Index(columnList = "order_no", unique = true),
    @Index(columnList = "pay_status")
})
public class SeckillOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 雪花算法生成的唯一订单号 */
    @Column(name = "order_no", nullable = false, unique = true, length = 32)
    private String orderNo;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    private Integer quantity = 1;

    /** 订单原价（分） */
    @Column(name = "total_amount", nullable = false)
    private Long totalAmount;

    /** 优惠券抵扣金额（分），0 表示未使用券 */
    @Column(name = "coupon_discount")
    private Long couponDiscount = 0L;

    /** 使用的用户优惠券 ID */
    @Column(name = "user_coupon_id")
    private Long userCouponId;

    /** 实付金额（分），支付时若使用券则为 totalAmount - couponDiscount */
    @Column(name = "pay_amount")
    private Long payAmount;

    /** 支付状态：PENDING-待支付, PAID-已支付, CANCELLED-已取消 */
    @Column(name = "pay_status", nullable = false, length = 20)
    private String payStatus = "PENDING";

    @Column(name = "address_id")
    private Long addressId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "pay_time")
    private Instant payTime;

    /** 乐观锁版本号 */
    @Version
    private Integer version = 0;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getOrderNo() { return orderNo; }
    public void setOrderNo(String orderNo) { this.orderNo = orderNo; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }
    public Long getTotalAmount() { return totalAmount; }
    public void setTotalAmount(Long totalAmount) { this.totalAmount = totalAmount; }
    public Long getCouponDiscount() { return couponDiscount; }
    public void setCouponDiscount(Long couponDiscount) { this.couponDiscount = couponDiscount; }
    public Long getUserCouponId() { return userCouponId; }
    public void setUserCouponId(Long userCouponId) { this.userCouponId = userCouponId; }
    public Long getPayAmount() { return payAmount; }
    public void setPayAmount(Long payAmount) { this.payAmount = payAmount; }
    /** 实付金额：若已支付且使用券则为 payAmount，否则为 totalAmount */
    public long getEffectivePayAmount() { return payAmount != null ? payAmount : totalAmount; }
    public String getPayStatus() { return payStatus; }
    public void setPayStatus(String payStatus) { this.payStatus = payStatus; }
    public Long getAddressId() { return addressId; }
    public void setAddressId(Long addressId) { this.addressId = addressId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getPayTime() { return payTime; }
    public void setPayTime(Instant payTime) { this.payTime = payTime; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
}
