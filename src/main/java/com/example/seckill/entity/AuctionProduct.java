package com.example.seckill.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * 竞价商品（与秒杀商品独立）：管理员上架，有结束时间，到期自动结束，最高出价者需付款。
 */
@Entity
@Table(name = "auction_product", indexes = {
    @Index(columnList = "status"),
    @Index(columnList = "end_time")
})
public class AuctionProduct {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(length = 1000)
    private String description;

    /** 起拍价（分） */
    @Column(name = "start_price", nullable = false)
    private Integer startPrice;

    /** 竞价结束时间 */
    @Column(name = "end_time", nullable = false)
    private Instant endTime;

    /** 状态：ACTIVE-竞价中, ENDED-已结束 */
    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    /** 最高出价者用户ID（结束时写入） */
    @Column(name = "highest_bidder_id")
    private Long highestBidderId;

    /** 最高出价（分）（结束时写入） */
    @Column(name = "highest_bid_price")
    private Integer highestBidPrice;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Integer getStartPrice() { return startPrice; }
    public void setStartPrice(Integer startPrice) { this.startPrice = startPrice; }
    public Instant getEndTime() { return endTime; }
    public void setEndTime(Instant endTime) { this.endTime = endTime; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getHighestBidderId() { return highestBidderId; }
    public void setHighestBidderId(Long highestBidderId) { this.highestBidderId = highestBidderId; }
    public Integer getHighestBidPrice() { return highestBidPrice; }
    public void setHighestBidPrice(Integer highestBidPrice) { this.highestBidPrice = highestBidPrice; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
