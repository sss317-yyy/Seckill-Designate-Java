package com.example.seckill.service;

import com.example.seckill.constant.RedisKey;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * 高并发指标：QPS、秒杀成功数、商品已抢件数、限流拒绝数、缓存命中率。
 */
@Service
public class SeckillMetricsService {

    private static final int METRICS_TTL_SECONDS = 120;

    private final StringRedisTemplate redis;

    public SeckillMetricsService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** 记录一次秒杀请求（用于 QPS） */
    public void recordSeckillRequest() {
        try {
            long sec = System.currentTimeMillis() / 1000;
            String key = RedisKey.metricsReq(sec);
            redis.opsForValue().increment(key);
            redis.expire(key, METRICS_TTL_SECONDS, TimeUnit.SECONDS);
        } catch (Exception ignored) {}
    }

    /** 记录一次秒杀成功 */
    public void recordSeckillSuccess() {
        try {
            long sec = System.currentTimeMillis() / 1000;
            String key = RedisKey.metricsSuccess(sec);
            redis.opsForValue().increment(key);
            redis.expire(key, METRICS_TTL_SECONDS, TimeUnit.SECONDS);
        } catch (Exception ignored) {}
    }

    /** 记录商品已抢件数（成功时 +quantity） */
    public void recordSold(Long productId, int quantity) {
        if (productId == null || quantity <= 0) return;
        try {
            redis.opsForValue().increment(RedisKey.soldCount(productId), quantity);
        } catch (Exception ignored) {}
    }

    /** 获取商品已抢件数 */
    public long getSoldCount(Long productId) {
        if (productId == null) return 0;
        try {
            String v = redis.opsForValue().get(RedisKey.soldCount(productId));
            return v != null ? Long.parseLong(v) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /** 记录限流拒绝 */
    public void recordLimitReject() {
        try {
            redis.opsForValue().increment(RedisKey.LIMIT_REJECT_COUNT);
        } catch (Exception ignored) {}
    }

    /** 获取限流拒绝总次数 */
    public long getLimitRejectCount() {
        try {
            String v = redis.opsForValue().get(RedisKey.LIMIT_REJECT_COUNT);
            return v != null ? Long.parseLong(v) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /** 记录缓存命中 */
    public void recordCacheHit() {
        try {
            redis.opsForValue().increment(RedisKey.CACHE_HIT_COUNT);
        } catch (Exception ignored) {}
    }

    /** 记录缓存未命中 */
    public void recordCacheMiss() {
        try {
            redis.opsForValue().increment(RedisKey.CACHE_MISS_COUNT);
        } catch (Exception ignored) {}
    }

    /** 获取缓存命中率：hitCount, missCount, hitRate(0-1) */
    public Map<String, Object> getCacheStats() {
        Map<String, Object> m = new LinkedHashMap<>();
        try {
            long hit = 0, miss = 0;
            String h = redis.opsForValue().get(RedisKey.CACHE_HIT_COUNT);
            String ms = redis.opsForValue().get(RedisKey.CACHE_MISS_COUNT);
            if (h != null) hit = Long.parseLong(h);
            if (ms != null) miss = Long.parseLong(ms);
            m.put("hitCount", hit);
            m.put("missCount", miss);
            long total = hit + miss;
            m.put("hitRate", total > 0 ? (double) hit / total : 0.0);
        } catch (Exception e) {
            m.put("hitCount", 0);
            m.put("missCount", 0);
            m.put("hitRate", 0.0);
        }
        return m;
    }

    /** 最近 60 秒每秒的请求数、成功数，以及当前 QPS、最近 1 分钟总请求/总成功 */
    public Map<String, Object> getRealtimeMetrics() {
        long nowSec = System.currentTimeMillis() / 1000;
        List<Long> reqPerSec = new ArrayList<>();
        List<Long> successPerSec = new ArrayList<>();
        long totalReq = 0, totalSuccess = 0;
        try {
            for (int i = 59; i >= 0; i--) {
                long sec = nowSec - i;
                String r = redis.opsForValue().get(RedisKey.metricsReq(sec));
                String s = redis.opsForValue().get(RedisKey.metricsSuccess(sec));
                long rv = r != null ? Long.parseLong(r) : 0;
                long sv = s != null ? Long.parseLong(s) : 0;
                reqPerSec.add(rv);
                successPerSec.add(sv);
                totalReq += rv;
                totalSuccess += sv;
            }
        } catch (Exception ignored) {}
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("reqPerSec", reqPerSec);
        m.put("successPerSec", successPerSec);
        m.put("totalReqLast60", totalReq);
        m.put("totalSuccessLast60", totalSuccess);
        m.put("currentQPS", reqPerSec.isEmpty() ? 0 : reqPerSec.get(reqPerSec.size() - 1));
        return m;
    }
}
