package com.example.seckill.service;

import com.example.seckill.constant.RedisKey;
import com.example.seckill.entity.Product;
import com.example.seckill.repository.ProductRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * 秒杀提醒 / 订阅服务：基于 Redis 预约 Key。
 */
@Service
public class SeckillSubscriptionService {

    private final StringRedisTemplate redis;
    private final ProductRepository productRepository;

    public SeckillSubscriptionService(StringRedisTemplate redis,
                                      ProductRepository productRepository) {
        this.redis = redis;
        this.productRepository = productRepository;
    }

    /**
     * 订阅某个商品的秒杀提醒。
     */
    public Map<String, Object> subscribe(Long userId, Long productId) {
        Map<String, Object> result = new HashMap<>();
        if (userId == null || productId == null) {
            result.put("success", false);
            result.put("message", "参数不能为空");
            return result;
        }
        Product product = productRepository.findById(productId).orElse(null);
        if (product == null || product.getStatus() == null || product.getStatus() != 1) {
            result.put("success", false);
            result.put("message", "商品不存在或已下架");
            return result;
        }
        Instant now = Instant.now();
        Instant start = product.getSeckillStartTime();
        if (start != null && now.isAfter(start)) {
            result.put("success", false);
            result.put("message", "活动已开始或已结束，无需订阅");
            return result;
        }
        try {
            String usersKey = RedisKey.reservationUsers(productId);
            String userKey = RedisKey.userReservations(userId);
            redis.opsForSet().add(usersKey, String.valueOf(userId));
            redis.opsForSet().add(userKey, String.valueOf(productId));
            Long count = redis.opsForSet().size(usersKey);
            if (count != null) {
                redis.opsForValue().set(RedisKey.reservationCount(productId), String.valueOf(count));
            }
            result.put("success", true);
            result.put("message", "订阅成功，开抢前会在界面提示您");
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "订阅失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 取消订阅。
     */
    public Map<String, Object> unsubscribe(Long userId, Long productId) {
        Map<String, Object> result = new HashMap<>();
        if (userId == null || productId == null) {
            result.put("success", false);
            result.put("message", "参数不能为空");
            return result;
        }
        try {
            String usersKey = RedisKey.reservationUsers(productId);
            String userKey = RedisKey.userReservations(userId);
            redis.opsForSet().remove(usersKey, String.valueOf(userId));
            redis.opsForSet().remove(userKey, String.valueOf(productId));
            Long count = redis.opsForSet().size(usersKey);
            if (count != null) {
                redis.opsForValue().set(RedisKey.reservationCount(productId), String.valueOf(count));
            }
            result.put("success", true);
            result.put("message", "已取消订阅");
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "取消失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 当前用户所有订阅的商品（简要信息）。
     */
    public List<Map<String, Object>> listSubscriptions(Long userId) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (userId == null) {
            return list;
        }
        try {
            String key = RedisKey.userReservations(userId);
            Set<String> pids = redis.opsForSet().members(key);
            if (pids == null || pids.isEmpty()) {
                return list;
            }
            List<Long> ids = new ArrayList<>();
            for (String s : pids) {
                try {
                    ids.add(Long.parseLong(s));
                } catch (NumberFormatException ignored) {}
            }
            if (ids.isEmpty()) {
                return list;
            }
            List<Product> products = productRepository.findAllById(ids);
            for (Product p : products) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("productId", p.getId());
                m.put("name", p.getName());
                m.put("seckillStartTime", p.getSeckillStartTime());
                m.put("seckillEndTime", p.getSeckillEndTime());
                m.put("status", p.getStatus());
                list.add(m);
            }
        } catch (Exception ignored) {}
        return list;
    }

    /**
     * 获取在 futureMinutes 分钟内即将开始、且当前用户已订阅的秒杀活动，用于前端轮询提示。
     */
    public List<Map<String, Object>> listUpcomingReminders(Long userId, int futureMinutes) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (userId == null) {
            return result;
        }
        if (futureMinutes <= 0 || futureMinutes > 1440) {
            futureMinutes = 30;
        }
        Instant now = Instant.now();
        Instant end = now.plus(futureMinutes, ChronoUnit.MINUTES);
        for (Map<String, Object> sub : listSubscriptions(userId)) {
            Instant start = (Instant) sub.get("seckillStartTime");
            if (start != null && start.isAfter(now) && !start.isAfter(end)) {
                result.add(sub);
            }
        }
        return result;
    }

    /**
     * 查询当前用户对某商品的订阅状态。
     */
    public boolean isSubscribed(Long userId, Long productId) {
        if (userId == null || productId == null) return false;
        try {
            String usersKey = RedisKey.reservationUsers(productId);
            Boolean member = redis.opsForSet().isMember(usersKey, String.valueOf(userId));
            return Boolean.TRUE.equals(member);
        } catch (Exception e) {
            return false;
        }
    }
}

