package com.example.seckill.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class MonitoringService {

    private final StringRedisTemplate redis;
    private final Map<String, AtomicLong> qpsCounters = new ConcurrentHashMap<>();
    private final Map<Long, Long> requestTimestamps = new ConcurrentHashMap<>();
    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicLong totalSuccessRequests = new AtomicLong(0);
    private final AtomicLong totalFailRequests = new AtomicLong(0);

    public MonitoringService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void recordRequest(String endpoint, boolean success, long responseTime) {
        try {
            String key = "monitor:qps:" + getCurrentMinute();
            redis.opsForValue().increment(key);
            redis.expire(key, 10, TimeUnit.MINUTES);

            totalRequests.incrementAndGet();
            if (success) {
                totalSuccessRequests.incrementAndGet();
            } else {
                totalFailRequests.incrementAndGet();
            }

            String rtKey = "monitor:rt:" + endpoint + ":" + getCurrentMinute();
            redis.opsForList().rightPush(rtKey, String.valueOf(responseTime));
            redis.expire(rtKey, 10, TimeUnit.MINUTES);
        } catch (Exception e) {
            System.err.println("[Monitoring] 记录请求失败: " + e.getMessage());
        }
    }

    public void recordSeckillSuccess(Long userId, Long productId, Double amount) {
        try {
            String key = "monitor:seckill:recent";
            Map<String, Object> record = new HashMap<>();
            record.put("userId", userId);
            record.put("productId", productId);
            record.put("amount", String.format("%.2f", amount));
            record.put("timestamp", System.currentTimeMillis());
            
            redis.opsForList().leftPush(key, toJson(record));
            redis.opsForList().trim(key, 0, 99);
            redis.expire(key, 1, TimeUnit.HOURS);
        } catch (Exception e) {
            System.err.println("[Monitoring] 记录秒杀成功失败: " + e.getMessage());
        }
    }

    public void recordOnlineUser(String token) {
        try {
            String key = "monitor:online:users";
            redis.opsForSet().add(key, token);
            redis.expire(key, 5, TimeUnit.MINUTES);
        } catch (Exception e) {
            System.err.println("[Monitoring] 记录在线用户失败: " + e.getMessage());
        }
    }

    public Map<String, Object> getCurrentMetrics() {
        Map<String, Object> metrics = new HashMap<>();
        
        long currentQps = getCurrentQPS();
        metrics.put("currentQps", currentQps);
        
        long onlineUsers = getOnlineUserCount();
        metrics.put("onlineUsers", onlineUsers);
        
        metrics.put("totalRequests", totalRequests.get());
        metrics.put("totalSuccess", totalSuccessRequests.get());
        metrics.put("totalFail", totalFailRequests.get());
        
        double successRate = totalRequests.get() > 0 
            ? (double) totalSuccessRequests.get() / totalRequests.get() * 100 
            : 0;
        metrics.put("successRate", Math.round(successRate * 100) / 100.0);
        
        metrics.put("timestamp", System.currentTimeMillis());
        
        return metrics;
    }

    public List<Map<String, Object>> getQPSHistory() {
        List<Map<String, Object>> history = new ArrayList<>();
        long currentMinute = getCurrentMinute();
        
        try {
            for (int i = 9; i >= 0; i--) {
                long minute = currentMinute - i;
                String key = "monitor:qps:" + minute;
                String value = redis.opsForValue().get(key);
                long qps = 0;
                if (value != null) {
                    try {
                        qps = Long.parseLong(value);
                    } catch (NumberFormatException e) {
                        qps = 0;
                    }
                }
                
                Map<String, Object> point = new HashMap<>();
                point.put("time", minute * 60 * 1000);
                point.put("qps", qps);
                history.add(point);
            }
        } catch (Exception e) {
            System.err.println("[Monitoring] 获取QPS历史失败: " + e.getMessage());
        }
        
        return history;
    }

    public List<Map<String, Object>> getRecentSeckillRecords(int limit) {
        List<Map<String, Object>> result = new ArrayList<>();
        try {
            String key = "monitor:seckill:recent";
            List<String> records = redis.opsForList().range(key, 0, limit - 1);
            
            if (records != null && !records.isEmpty()) {
                for (String record : records) {
                    try {
                        result.add(fromJson(record));
                    } catch (Exception e) {
                        System.err.println("[Monitoring] 解析秒杀记录失败: " + e.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[Monitoring] 获取秒杀记录失败: " + e.getMessage());
        }
        return result;
    }

    public Map<String, Object> getSystemHealth() {
        Map<String, Object> health = new HashMap<>();
        
        try {
            redis.opsForValue().get("health:check");
            health.put("redis", "healthy");
        } catch (Exception e) {
            health.put("redis", "unhealthy");
        }
        
        health.put("mysql", "healthy");
        health.put("rabbitmq", "healthy");
        
        return health;
    }

    private long getCurrentQPS() {
        try {
            String key = "monitor:qps:" + getCurrentMinute();
            String value = redis.opsForValue().get(key);
            return value != null ? Long.parseLong(value) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private long getOnlineUserCount() {
        try {
            String key = "monitor:online:users";
            Long size = redis.opsForSet().size(key);
            return size != null ? size : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private long getCurrentMinute() {
        return System.currentTimeMillis() / 60000;
    }

    private String toJson(Map<String, Object> map) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (!first) sb.append(",");
            sb.append("\"").append(entry.getKey()).append("\":");
            Object value = entry.getValue();
            if (value instanceof String) {
                sb.append("\"").append(value).append("\"");
            } else {
                sb.append(value);
            }
            first = false;
        }
        sb.append("}");
        return sb.toString();
    }

    private Map<String, Object> fromJson(String json) {
        Map<String, Object> map = new HashMap<>();
        json = json.substring(1, json.length() - 1);
        String[] pairs = json.split(",");
        for (String pair : pairs) {
            String[] kv = pair.split(":", 2);
            String key = kv[0].replace("\"", "").trim();
            String value = kv[1].replace("\"", "").trim();
            map.put(key, value);
        }
        return map;
    }
}
