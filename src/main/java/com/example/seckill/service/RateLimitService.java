package com.example.seckill.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * 接口防刷：登录/注册单 IP 1 分钟内最多 N 次（Redis 实现）。
 * 本地开发环境（localhost/127.0.0.1）放宽限制到100次，方便多账号测试。
 * Redis 不可用时自动放行，不阻塞正常功能。拒绝时记录限流指标。
 */
@Service
public class RateLimitService {

    private static final String AUTH_LIMIT_PREFIX = "seckill:limit:auth:ip:";
    private static final String SECKILL_LIMIT_PREFIX = "seckill:limit:trade:seckill:";
    private static final String COUPON_LIMIT_PREFIX = "seckill:limit:trade:coupon:";
    private static final int AUTH_LIMIT_MAX = 5;
    private static final int AUTH_LIMIT_MAX_LOCAL = 100; // 本地开发环境放宽限制
    private static final long AUTH_LIMIT_WINDOW_SECONDS = 60;
    private static final int SECKILL_LIMIT_MAX = 8;
    private static final int SECKILL_LIMIT_MAX_LOCAL = 40;
    private static final long SECKILL_LIMIT_WINDOW_SECONDS = 10;
    private static final int COUPON_LIMIT_MAX = 6;
    private static final int COUPON_LIMIT_MAX_LOCAL = 30;
    private static final long COUPON_LIMIT_WINDOW_SECONDS = 30;

    private final StringRedisTemplate redis;
    private final SeckillMetricsService metricsService;

    public RateLimitService(StringRedisTemplate redis, SeckillMetricsService metricsService) {
        this.redis = redis;
        this.metricsService = metricsService;
    }

    public boolean tryAuthByIp(String clientIp) {
        try {
            String key = AUTH_LIMIT_PREFIX + clientIp;
            int maxLimit = isLocalIp(clientIp) ? AUTH_LIMIT_MAX_LOCAL : AUTH_LIMIT_MAX;
            return tryWindowLimit(key, maxLimit, AUTH_LIMIT_WINDOW_SECONDS);
        } catch (Exception e) {
            return true;
        }
    }

    public boolean trySeckill(Long userId, String clientIp) {
        try {
            String key = SECKILL_LIMIT_PREFIX + buildSubject(userId, clientIp);
            int maxLimit = isLocalIp(clientIp) ? SECKILL_LIMIT_MAX_LOCAL : SECKILL_LIMIT_MAX;
            return tryWindowLimit(key, maxLimit, SECKILL_LIMIT_WINDOW_SECONDS);
        } catch (Exception e) {
            return true;
        }
    }

    public boolean tryCouponClaim(Long userId, String clientIp) {
        try {
            String key = COUPON_LIMIT_PREFIX + buildSubject(userId, clientIp);
            int maxLimit = isLocalIp(clientIp) ? COUPON_LIMIT_MAX_LOCAL : COUPON_LIMIT_MAX;
            return tryWindowLimit(key, maxLimit, COUPON_LIMIT_WINDOW_SECONDS);
        } catch (Exception e) {
            return true;
        }
    }

    private boolean tryWindowLimit(String key, int maxLimit, long windowSeconds) {
        Long count = redis.opsForValue().increment(key);
        if (count == null) return true;
        if (count == 1) {
            redis.expire(key, windowSeconds, TimeUnit.SECONDS);
        }
        if (count > maxLimit) {
            metricsService.recordLimitReject();
            return false;
        }
        return true;
    }

    private String buildSubject(Long userId, String clientIp) {
        if (userId != null) {
            return "user:" + userId;
        }
        return "ip:" + (clientIp != null ? clientIp : "unknown");
    }

    private boolean isLocalIp(String ip) {
        if (ip == null) return false;
        return ip.equals("127.0.0.1") || ip.equals("localhost") || ip.equals("0:0:0:0:0:0:0:1") || ip.startsWith("192.168.") || ip.startsWith("10.");
    }
}
