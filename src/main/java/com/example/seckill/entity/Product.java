package com.example.seckill.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * 秒杀商品：支持配置秒杀开始/结束时间、库存、原价/秒杀价
 */
@Entity
@Table(name = "product")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    /** 商品描述 */
    @Column(length = 1000)
    private String description;

    /** 商品图片URL */
    @Column(length = 500)
    private String imageUrl;

    /** 分类ID */
    private Long categoryId;

    /** 库存数量 */
    private Integer stock = 0;

    /** 状态：0下架 1上架 */
    private Integer status = 1;

    /** 秒杀价（分） */
    private Long seckillPrice;

    /** 原价（分） */
    private Long originalPrice;

    /** 秒杀开始时间 */
    @Column(name = "seckill_start_time")
    private Instant seckillStartTime;

    /** 秒杀结束时间 */
    @Column(name = "seckill_end_time")
    private Instant seckillEndTime;

    /** 浏览量 */
    private Long viewCount = 0L;

    /** 销量 */
    private Long salesCount = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
    public Integer getStock() { return stock; }
    public void setStock(Integer stock) { this.stock = stock; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public Long getSeckillPrice() { return seckillPrice; }
    public void setSeckillPrice(Long seckillPrice) { this.seckillPrice = seckillPrice; }
    public Long getOriginalPrice() { return originalPrice; }
    public void setOriginalPrice(Long originalPrice) { this.originalPrice = originalPrice; }
    public Instant getSeckillStartTime() { return seckillStartTime; }
    public void setSeckillStartTime(Instant seckillStartTime) { this.seckillStartTime = seckillStartTime; }
    public Instant getSeckillEndTime() { return seckillEndTime; }
    public void setSeckillEndTime(Instant seckillEndTime) { this.seckillEndTime = seckillEndTime; }
    public Long getViewCount() { return viewCount; }
    public void setViewCount(Long viewCount) { this.viewCount = viewCount; }
    public Long getSalesCount() { return salesCount; }
    public void setSalesCount(Long salesCount) { this.salesCount = salesCount; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
