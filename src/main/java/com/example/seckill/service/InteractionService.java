package com.example.seckill.service;

import com.example.seckill.constant.RedisKey;
import com.example.seckill.entity.Product;
import com.example.seckill.repository.ProductRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * 高并发互动服务：点赞、评论/弹幕、库存进度
 * 全部基于 Redis 实现，支持高并发场景
 */
@Service
public class InteractionService {

    private final StringRedisTemplate redis;
    private final ProductRepository productRepository;

    public InteractionService(StringRedisTemplate redis, ProductRepository productRepository) {
        this.redis = redis;
        this.productRepository = productRepository;
    }

    // ==================== 点赞功能 ====================

    /**
     * 点赞商品
     * @return 点赞结果：success, alreadyLiked, 或错误信息
     */
    public Map<String, Object> likeProduct(Long productId, Long userId) {
        Map<String, Object> result = new HashMap<>();
        try {
            String likedKey = RedisKey.userLiked(productId);
            String likesKey = RedisKey.productLikes(productId);
            String likingKey = RedisKey.likingUsers(productId);

            // 检查是否已点赞（防重复）
            Boolean isMember = redis.opsForSet().isMember(likedKey, String.valueOf(userId));
            if (Boolean.TRUE.equals(isMember)) {
                result.put("success", false);
                result.put("message", "您已经点过赞了");
                result.put("alreadyLiked", true);
                return result;
            }

            // 记录正在点赞（模拟实时点赞人数）
            redis.opsForSet().add(likingKey, String.valueOf(userId));
            redis.expire(likingKey, 10, TimeUnit.SECONDS);

            // 添加点赞记录
            redis.opsForSet().add(likedKey, String.valueOf(userId));
            redis.expire(likedKey, 7, TimeUnit.DAYS);

            // 增加点赞数
            redis.opsForValue().increment(likesKey);

            // 短暂延迟后移除"正在点赞"状态
            new Thread(() -> {
                try {
                    Thread.sleep(3000);
                    redis.opsForSet().remove(likingKey, String.valueOf(userId));
                } catch (Exception ignored) {}
            }).start();

            result.put("success", true);
            result.put("message", "点赞成功");
            result.put("likeCount", getLikeCount(productId));
            result.put("likingCount", getLikingCount(productId));
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "点赞失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 取消点赞
     */
    public Map<String, Object> unlikeProduct(Long productId, Long userId) {
        Map<String, Object> result = new HashMap<>();
        try {
            String likedKey = RedisKey.userLiked(productId);
            String likesKey = RedisKey.productLikes(productId);

            // 检查是否已点赞
            Boolean isMember = redis.opsForSet().isMember(likedKey, String.valueOf(userId));
            if (!Boolean.TRUE.equals(isMember)) {
                result.put("success", false);
                result.put("message", "您还没有点赞");
                return result;
            }

            // 移除点赞记录
            redis.opsForSet().remove(likedKey, String.valueOf(userId));

            // 减少点赞数
            redis.opsForValue().decrement(likesKey);

            result.put("success", true);
            result.put("message", "已取消点赞");
            result.put("likeCount", getLikeCount(productId));
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "取消点赞失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 获取点赞数
     */
    public long getLikeCount(Long productId) {
        try {
            String val = redis.opsForValue().get(RedisKey.productLikes(productId));
            return val != null ? Long.parseLong(val) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * 获取正在点赞的人数
     */
    public long getLikingCount(Long productId) {
        try {
            Long size = redis.opsForSet().size(RedisKey.likingUsers(productId));
            return size != null ? size : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * 检查用户是否已点赞
     */
    public boolean hasLiked(Long productId, Long userId) {
        try {
            Boolean isMember = redis.opsForSet().isMember(RedisKey.userLiked(productId), String.valueOf(userId));
            return Boolean.TRUE.equals(isMember);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 获取点赞状态（包含点赞数、正在点赞人数、用户是否已点赞）
     */
    public Map<String, Object> getLikeStatus(Long productId, Long userId) {
        Map<String, Object> status = new HashMap<>();
        status.put("likeCount", getLikeCount(productId));
        status.put("likingCount", getLikingCount(productId));
        status.put("hasLiked", userId != null && hasLiked(productId, userId));
        return status;
    }

    // ==================== 评论/弹幕功能 ====================

    /**
     * 发送评论/弹幕
     */
    public Map<String, Object> postComment(Long productId, Long userId, String nickname, String content) {
        Map<String, Object> result = new HashMap<>();
        try {
            if (content == null || content.trim().isEmpty()) {
                result.put("success", false);
                result.put("message", "评论内容不能为空");
                return result;
            }
            if (content.length() > 200) {
                result.put("success", false);
                result.put("message", "评论内容不能超过200字");
                return result;
            }

            String commentsKey = RedisKey.productComments(productId);
            String countKey = RedisKey.commentCount(productId);

            // 构建评论数据
            long timestamp = System.currentTimeMillis();
            String commentId = UUID.randomUUID().toString().substring(0, 8);
            String commentData = String.format("%s|%d|%s|%s|%d",
                    commentId, userId, nickname != null ? nickname : "匿名用户", content.trim(), timestamp);

            // 添加到评论列表（最新的在前面）
            redis.opsForList().leftPush(commentsKey, commentData);
            // 只保留最近500条评论
            redis.opsForList().trim(commentsKey, 0, 499);
            redis.expire(commentsKey, 24, TimeUnit.HOURS);

            // 增加评论计数
            redis.opsForValue().increment(countKey);
            redis.expire(countKey, 24, TimeUnit.HOURS);

            result.put("success", true);
            result.put("message", "评论成功");
            result.put("comment", parseComment(commentData));
            result.put("totalCount", getCommentCount(productId));
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "评论失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 获取评论列表
     */
    public List<Map<String, Object>> getComments(Long productId, int offset, int limit) {
        List<Map<String, Object>> comments = new ArrayList<>();
        try {
            String commentsKey = RedisKey.productComments(productId);
            List<String> list = redis.opsForList().range(commentsKey, offset, offset + limit - 1);
            if (list != null) {
                for (String data : list) {
                    Map<String, Object> comment = parseComment(data);
                    if (comment != null) {
                        comments.add(comment);
                    }
                }
            }
        } catch (Exception ignored) {}
        return comments;
    }

    /**
     * 获取最新评论（用于实时弹幕）
     */
    public List<Map<String, Object>> getLatestComments(Long productId, long sinceTimestamp) {
        List<Map<String, Object>> comments = new ArrayList<>();
        try {
            String commentsKey = RedisKey.productComments(productId);
            List<String> list = redis.opsForList().range(commentsKey, 0, 49);
            if (list != null) {
                for (String data : list) {
                    Map<String, Object> comment = parseComment(data);
                    if (comment != null) {
                        Long ts = (Long) comment.get("timestamp");
                        if (ts != null && ts > sinceTimestamp) {
                            comments.add(comment);
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        Collections.reverse(comments); // 按时间正序
        return comments;
    }

    /**
     * 获取评论总数
     */
    public long getCommentCount(Long productId) {
        try {
            String val = redis.opsForValue().get(RedisKey.commentCount(productId));
            return val != null ? Long.parseLong(val) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private Map<String, Object> parseComment(String data) {
        if (data == null) return null;
        String[] parts = data.split("\\|", 5);
        if (parts.length < 5) return null;
        Map<String, Object> comment = new HashMap<>();
        comment.put("id", parts[0]);
        comment.put("userId", Long.parseLong(parts[1]));
        comment.put("nickname", parts[2]);
        comment.put("content", parts[3]);
        comment.put("timestamp", Long.parseLong(parts[4]));
        return comment;
    }

    // ==================== 库存进度功能 ====================

    /**
     * 初始化商品初始库存（用于计算进度）
     */
    public void initProductStock(Long productId, int initialStock) {
        try {
            String key = RedisKey.initialStock(productId);
            // 只在不存在时设置
            redis.opsForValue().setIfAbsent(key, String.valueOf(initialStock));
            redis.expire(key, 7, TimeUnit.DAYS);
        } catch (Exception ignored) {}
    }

    /**
     * 获取库存进度信息（基于数据库当前库存 + Redis 已抢件数，与真实秒杀行为一致）
     */
    public Map<String, Object> getStockProgress(Long productId) {
        Map<String, Object> progress = new HashMap<>();
        try {
            Product product = productRepository.findById(productId).orElse(null);
            if (product == null) {
                progress.put("error", "商品不存在");
                return progress;
            }
            int dbStock = product.getStock() != null ? product.getStock() : 0;
            String soldStr = redis.opsForValue().get(RedisKey.soldCount(productId));
            int soldCount = soldStr != null ? Integer.parseInt(soldStr) : 0;
            // 总可抢数量 = 当前数据库库存 + 已抢件数（与秒杀实际扣减一致）
            int totalStock = dbStock + soldCount;
            if (totalStock <= 0) totalStock = 1;
            double progressPct = (double) soldCount / totalStock * 100;
            progressPct = Math.min(100, Math.max(0, progressPct));

            String status = "normal";
            String message = "";
            if (progressPct >= 99) {
                status = "critical";
                message = "最后库存，手慢无！";
            } else if (progressPct >= 80) {
                status = "warning";
                message = "库存仅剩 " + (100 - (int) progressPct) + "%！";
            } else if (progressPct >= 50) {
                status = "hot";
                message = "热卖中，已抢购过半！";
            }

            progress.put("productId", productId);
            progress.put("productName", product.getName());
            progress.put("initialStock", totalStock);
            progress.put("currentStock", dbStock);
            progress.put("soldCount", soldCount);
            progress.put("progressPct", Math.round(progressPct * 10) / 10.0);
            progress.put("status", status);
            progress.put("message", message);
        } catch (Exception e) {
            progress.put("error", "获取进度失败：" + e.getMessage());
        }
        return progress;
    }

    /**
     * 批量获取多个商品的库存进度
     */
    public List<Map<String, Object>> getBatchStockProgress(List<Long> productIds) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Long productId : productIds) {
            list.add(getStockProgress(productId));
        }
        return list;
    }
}
