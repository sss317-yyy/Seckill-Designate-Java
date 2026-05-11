package com.example.seckill.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * 竞价订单：竞价结束后为最高出价者生成，待付款。
 */
@Entity
@Table(name = "auction_order", indexes = {
    @Index(columnList = "user_id"),
    @Index(columnList = "order_no", unique = true),
    @Index(columnList = "pay_status")
})
public class AuctionOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_no", nullable = false, unique = true, length = 32)
    private String orderNo;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "auction_product_id", nullable = false)
    private Long auctionProductId;

    @Column(name = "product_name", nullable = false, length = 200)
    private String productName;

    @Column(name = "total_amount", nullable = false)
    private Long totalAmount;

    @Column(name = "pay_status", nullable = false, length = 20)
    private String payStatus = "PENDING";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "pay_time")
    private Instant payTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getOrderNo() { return orderNo; }
    public void setOrderNo(String orderNo) { this.orderNo = orderNo; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public Long getAuctionProductId() { return auctionProductId; }
    public void setAuctionProductId(Long auctionProductId) { this.auctionProductId = auctionProductId; }
    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }
    public Long getTotalAmount() { return totalAmount; }
    public void setTotalAmount(Long totalAmount) { this.totalAmount = totalAmount; }
    public String getPayStatus() { return payStatus; }
    public void setPayStatus(String payStatus) { this.payStatus = payStatus; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getPayTime() { return payTime; }
    public void setPayTime(Instant payTime) { this.payTime = payTime; }
}
