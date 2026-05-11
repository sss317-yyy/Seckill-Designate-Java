package com.example.seckill.service;

import com.example.seckill.constant.RedisKey;
import com.example.seckill.entity.Product;
import com.example.seckill.repository.ProductRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

/**
 * 秒杀预约/提醒服务：用户可以在秒杀开始前预约某个商品。
 */
@Service
public class ReservationService {

    private final StringRedisTemplate redis;
    private final ProductRepository productRepository;

    public ReservationService(StringRedisTemplate redis, ProductRepository productRepository) {
        this.redis = redis;
        this.productRepository = productRepository;
    }

    /**
     * 预约秒杀：在活动开始前且商品上架时允许预约。
     */
    public Map<String, Object> reserve(Long userId, Long productId) {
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
        if (product.getSeckillStartTime() == null || !now.isBefore(product.getSeckillStartTime())) {
            result.put("success", false);
            result.put("message", "当前不可预约，该场秒杀即将开始或已开始");
            return result;
        }
        try {
            String usersKey = RedisKey.reservationUsers(productId);
            Long added = redis.opsForSet().add(usersKey, String.valueOf(userId));
            if (added != null && added > 0) {
                redis.opsForValue().increment(RedisKey.reservationCount(productId));
                redis.opsForSet().add(RedisKey.userReservations(userId), String.valueOf(productId));
                result.put("success", true);
                result.put("message", "预约成功，将在秒杀开始前收到提醒（前端轮询展示）");
            } else {
                result.put("success", true);
                result.put("message", "您已预约该商品");
            }
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "预约失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 取消预约。
     */
    public Map<String, Object> cancel(Long userId, Long productId) {
        Map<String, Object> result = new HashMap<>();
        if (userId == null || productId == null) {
            result.put("success", false);
            result.put("message", "参数不能为空");
            return result;
        }
        try {
            String usersKey = RedisKey.reservationUsers(productId);
            Long removed = redis.opsForSet().remove(usersKey, String.valueOf(userId));
            if (removed != null && removed > 0) {
                // 计数减一（最小为0）
                String cntKey = RedisKey.reservationCount(productId);
                String val = redis.opsForValue().get(cntKey);
                if (val != null) {
                    try {
                        long c = Long.parseLong(val);
                        if (c > 0) {
                            redis.opsForValue().set(cntKey, String.valueOf(c - 1));
                        }
                    } catch (NumberFormatException ignored) {}
                }
                redis.opsForSet().remove(RedisKey.userReservations(userId), String.valueOf(productId));
                result.put("success", true);
                result.put("message", "已取消预约");
            } else {
                result.put("success", true);
                result.put("message", "您尚未预约该商品");
            }
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "取消预约失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 查询单个商品的预约状态与人数。
     */
    public Map<String, Object> getStatus(Long userId, Long productId) {
        Map<String, Object> map = new HashMap<>();
        map.put("productId", productId);
        try {
            String usersKey = RedisKey.reservationUsers(productId);
            String countKey = RedisKey.reservationCount(productId);
            Long size = redis.opsForSet().size(usersKey);
            String val = redis.opsForValue().get(countKey);
            long cnt = 0;
            if (val != null) {
                try {
                    cnt = Long.parseLong(val);
                } catch (NumberFormatException ignored) {
                    cnt = size != null ? size : 0;
                }
            } else if (size != null) {
                cnt = size;
            }
            map.put("reservedCount", cnt);
            if (userId != null) {
                Boolean member = redis.opsForSet().isMember(usersKey, String.valueOf(userId));
                map.put("reserved", Boolean.TRUE.equals(member));
            } else {
                map.put("reserved", false);
            }
        } catch (Exception e) {
            map.put("reserved", false);
            map.put("reservedCount", 0);
        }
        return map;
    }

    /**
     * 我的预约列表：按商品时间和ID返回。
     */
    public List<Map<String, Object>> listMyReservations(Long userId) {
        if (userId == null) return List.of();
        try {
            var ids = redis.opsForSet().members(RedisKey.userReservations(userId));
            if (ids == null || ids.isEmpty()) return List.of();
            List<Long> productIds = new ArrayList<>();
            for (String s : ids) {
                try {
                    productIds.add(Long.parseLong(s));
                } catch (NumberFormatException ignored) {}
            }
            if (productIds.isEmpty()) return List.of();
            List<Product> products = productRepository.findAllById(productIds);
            List<Map<String, Object>> list = new ArrayList<>();
            for (Product p : products) {
                Map<String, Object> m = new HashMap<>();
                m.put("productId", p.getId());
                m.put("name", p.getName());
                m.put("seckillStartTime", p.getSeckillStartTime());
                m.put("seckillEndTime", p.getSeckillEndTime());
                Map<String, Object> status = getStatus(userId, p.getId());
                m.put("reserved", status.get("reserved"));
                m.put("reservedCount", status.get("reservedCount"));
                list.add(m);
            }
            list.sort(Comparator.comparing((Map<String, Object> m) -> {
                Object t = m.get("seckillStartTime");
                return t instanceof Instant ? (Instant) t : Instant.EPOCH;
            }));
            return list;
        } catch (Exception e) {
            return List.of();
        }
    }

    /**
     * 秒杀成功后可调用：自动清除该商品的预约状态，避免数据残留。
     */
    public void clearReservation(Long userId, Long productId) {
        if (userId == null || productId == null) return;
        try {
            redis.opsForSet().remove(RedisKey.reservationUsers(productId), String.valueOf(userId));
            redis.opsForSet().remove(RedisKey.userReservations(userId), String.valueOf(productId));
        } catch (Exception ignored) {}
    }
}

