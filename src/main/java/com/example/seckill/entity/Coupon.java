package com.example.seckill.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * 优惠券
 */
@Entity
@Table(name = "coupon")
public class Coupon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    /** 优惠券类型：AMOUNT=满减 PERCENT=折扣 */
    @Column(length = 20)
    private String type = "AMOUNT";

    /** 优惠金额（分）或折扣比例（如85表示8.5折） */
    private Long value;

    /** 使用门槛金额（分），0表示无门槛 */
    private Long minAmount = 0L;

    /** 总数量 */
    private Integer totalCount = 0;

    /** 已领取数量 */
    private Integer usedCount = 0;

    /** 每人限领数量 */
    private Integer limitPerUser = 1;

    /** 生效开始时间 */
    @Column(name = "start_time")
    private Instant startTime;

    /** 生效结束时间 */
    @Column(name = "end_time")
    private Instant endTime;

    /** 状态：0禁用 1启用 */
    private Integer status = 1;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public Long getValue() { return value; }
    public void setValue(Long value) { this.value = value; }
    public Long getMinAmount() { return minAmount; }
    public void setMinAmount(Long minAmount) { this.minAmount = minAmount; }
    public Integer getTotalCount() { return totalCount; }
    public void setTotalCount(Integer totalCount) { this.totalCount = totalCount; }
    public Integer getUsedCount() { return usedCount; }
    public void setUsedCount(Integer usedCount) { this.usedCount = usedCount; }
    public Integer getLimitPerUser() { return limitPerUser; }
    public void setLimitPerUser(Integer limitPerUser) { this.limitPerUser = limitPerUser; }
    public Instant getStartTime() { return startTime; }
    public void setStartTime(Instant startTime) { this.startTime = startTime; }
    public Instant getEndTime() { return endTime; }
    public void setEndTime(Instant endTime) { this.endTime = endTime; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    /** 计算优惠金额 */
    public long calculateDiscount(long orderAmount) {
        if ("AMOUNT".equals(type)) {
            return value != null ? value : 0L;
        } else if ("PERCENT".equals(type)) {
            // value=85 表示8.5折，优惠 = 原价 * (100-85) / 100
            return value != null ? orderAmount * (100 - value) / 100 : 0L;
        }
        return 0L;
    }
}
