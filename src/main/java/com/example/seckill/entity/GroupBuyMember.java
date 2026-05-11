package com.example.seckill.entity;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * 拼团成员表：记录每个团员参与的拼团。
 */
@Entity
@Table(name = "group_buy_member", indexes = {
        @Index(columnList = "group_id"),
        @Index(columnList = "user_id")
})
public class GroupBuyMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 对应的拼团ID */
    @Column(name = "group_id", nullable = false)
    private Long groupId;

    /** 参团用户ID */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getGroupId() {
        return groupId;
    }

    public void setGroupId(Long groupId) {
        this.groupId = groupId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}

