package com.example.seckill.entity;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * 拼团活动主表：一条记录代表一个拼团团单（含团长、目标人数、状态等）。
 */
@Entity
@Table(name = "group_buy", indexes = {
        @Index(columnList = "product_id"),
        @Index(columnList = "leader_id"),
        @Index(columnList = "status")
})
public class GroupBuy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 团长用户ID */
    @Column(name = "leader_id", nullable = false)
    private Long leaderId;

    /** 商品ID */
    @Column(name = "product_id", nullable = false)
    private Long productId;

    /** 目标成团人数 */
    @Column(name = "target_size", nullable = false)
    private Integer targetSize;

    /** 当前已参团人数 */
    @Column(name = "joined_size", nullable = false)
    private Integer joinedSize = 1;

    /**
     * 状态：
     * PENDING-拼团中
     * SUCCESS-已成团（已自动生成订单）
     * FAILED-成团失败（到期人数不足）
     */
    @Column(name = "status", length = 20, nullable = false)
    private String status = "PENDING";

    /** 拼团截止时间（超过未成团则失败） */
    @Column(name = "expire_at", nullable = false)
    private Instant expireAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getLeaderId() {
        return leaderId;
    }

    public void setLeaderId(Long leaderId) {
        this.leaderId = leaderId;
    }

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public Integer getTargetSize() {
        return targetSize;
    }

    public void setTargetSize(Integer targetSize) {
        this.targetSize = targetSize;
    }

    public Integer getJoinedSize() {
        return joinedSize;
    }

    public void setJoinedSize(Integer joinedSize) {
        this.joinedSize = joinedSize;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getExpireAt() {
        return expireAt;
    }

    public void setExpireAt(Instant expireAt) {
        this.expireAt = expireAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}

