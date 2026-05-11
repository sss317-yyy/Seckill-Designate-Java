package com.example.seckill.service;

import com.example.seckill.entity.Product;
import com.example.seckill.entity.User;
import com.example.seckill.repository.ProductRepository;
import com.example.seckill.repository.UserRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 排行榜服务：使用Redis ZSet实现高并发排行榜
 * - 商品销量排行榜
 * - 用户消费排行榜
 * - 秒杀达人排行榜
 */
@Service
public class RankingService {

    private static final String PRODUCT_SALES_RANK = "rank:product:sales";
    private static final String USER_SPEND_RANK = "rank:user:spend";
    private static final String USER_SECKILL_RANK = "rank:user:seckill";

    private final StringRedisTemplate redis;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    public RankingService(StringRedisTemplate redis, ProductRepository productRepository,
                          UserRepository userRepository) {
        this.redis = redis;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    /** 记录商品销量（秒杀成功时调用） */
    public void recordProductSale(Long productId, int quantity) {
        redis.opsForZSet().incrementScore(PRODUCT_SALES_RANK, String.valueOf(productId), quantity);
    }

    /** 记录用户消费（支付成功时调用） */
    public void recordUserSpend(Long userId, long amount) {
        redis.opsForZSet().incrementScore(USER_SPEND_RANK, String.valueOf(userId), amount);
    }

    /** 记录用户秒杀次数 */
    public void recordUserSeckill(Long userId) {
        redis.opsForZSet().incrementScore(USER_SECKILL_RANK, String.valueOf(userId), 1);
    }

    /** 获取商品销量排行榜 */
    public List<Map<String, Object>> getProductSalesRank(int top) {
        Set<ZSetOperations.TypedTuple<String>> tuples = redis.opsForZSet()
                .reverseRangeWithScores(PRODUCT_SALES_RANK, 0, top - 1);
        if (tuples == null || tuples.isEmpty()) {
            return Collections.emptyList();
        }

        List<Map<String, Object>> result = new ArrayList<>();
        int rank = 1;
        for (ZSetOperations.TypedTuple<String> tuple : tuples) {
            Long productId = Long.parseLong(tuple.getValue());
            Double score = tuple.getScore();

            Map<String, Object> item = new HashMap<>();
            item.put("rank", rank++);
            item.put("productId", productId);
            item.put("salesCount", score != null ? score.longValue() : 0);

            // 获取商品信息
            productRepository.findById(productId).ifPresent(p -> {
                item.put("productName", p.getName());
                item.put("imageUrl", p.getImageUrl());
                item.put("seckillPrice", p.getSeckillPrice());
            });

            result.add(item);
        }
        return result;
    }

    /** 获取用户消费排行榜 */
    public List<Map<String, Object>> getUserSpendRank(int top) {
        Set<ZSetOperations.TypedTuple<String>> tuples = redis.opsForZSet()
                .reverseRangeWithScores(USER_SPEND_RANK, 0, top - 1);
        if (tuples == null || tuples.isEmpty()) {
            return Collections.emptyList();
        }

        List<Map<String, Object>> result = new ArrayList<>();
        int rank = 1;
        for (ZSetOperations.TypedTuple<String> tuple : tuples) {
            Long userId = Long.parseLong(tuple.getValue());
            Double score = tuple.getScore();

            Map<String, Object> item = new HashMap<>();
            item.put("rank", rank++);
            item.put("userId", userId);
            item.put("totalSpend", score != null ? score.longValue() : 0);

            // 获取用户信息（脱敏）
            userRepository.findById(userId).ifPresent(u -> {
                String phone = u.getPhone();
                item.put("userHint", phone.substring(0, 3) + "****" + phone.substring(7));
                item.put("nickname", u.getNickname());
                item.put("level", u.getLevel());
            });

            result.add(item);
        }
        return result;
    }

    /** 获取秒杀达人排行榜 */
    public List<Map<String, Object>> getSeckillRank(int top) {
        Set<ZSetOperations.TypedTuple<String>> tuples = redis.opsForZSet()
                .reverseRangeWithScores(USER_SECKILL_RANK, 0, top - 1);
        if (tuples == null || tuples.isEmpty()) {
            return Collections.emptyList();
        }

        List<Map<String, Object>> result = new ArrayList<>();
        int rank = 1;
        for (ZSetOperations.TypedTuple<String> tuple : tuples) {
            Long userId = Long.parseLong(tuple.getValue());
            Double score = tuple.getScore();

            Map<String, Object> item = new HashMap<>();
            item.put("rank", rank++);
            item.put("userId", userId);
            item.put("seckillCount", score != null ? score.intValue() : 0);

            userRepository.findById(userId).ifPresent(u -> {
                String phone = u.getPhone();
                item.put("userHint", phone.substring(0, 3) + "****" + phone.substring(7));
                item.put("nickname", u.getNickname());
                item.put("level", u.getLevel());
            });

            result.add(item);
        }
        return result;
    }

    /** 获取用户在各排行榜的排名 */
    public Map<String, Object> getUserRankInfo(Long userId) {
        Map<String, Object> info = new HashMap<>();

        Long spendRank = redis.opsForZSet().reverseRank(USER_SPEND_RANK, String.valueOf(userId));
        Double spendScore = redis.opsForZSet().score(USER_SPEND_RANK, String.valueOf(userId));
        info.put("spendRank", spendRank != null ? spendRank + 1 : null);
        info.put("totalSpend", spendScore != null ? spendScore.longValue() : 0);

        Long seckillRank = redis.opsForZSet().reverseRank(USER_SECKILL_RANK, String.valueOf(userId));
        Double seckillScore = redis.opsForZSet().score(USER_SECKILL_RANK, String.valueOf(userId));
        info.put("seckillRank", seckillRank != null ? seckillRank + 1 : null);
        info.put("seckillCount", seckillScore != null ? seckillScore.intValue() : 0);

        return info;
    }
}
