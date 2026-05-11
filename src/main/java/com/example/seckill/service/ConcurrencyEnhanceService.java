package com.example.seckill.service;

import com.example.seckill.constant.RedisKey;
import com.example.seckill.entity.Product;
import com.example.seckill.repository.ProductRepository;
import com.example.seckill.repository.SeckillOrderRepository;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * 高并发增强功能：排队资格票据化、候补机制、动态定价、库存分批释放
 */
@Service
public class ConcurrencyEnhanceService {

    private final StringRedisTemplate redis;
    private final RedissonClient redisson;
    private final ProductRepository productRepository;
    private final SeckillOrderRepository orderRepository;
    private final SeckillService seckillService;
    private final SeckillMetricsService metricsService;

    public ConcurrencyEnhanceService(StringRedisTemplate redis, RedissonClient redisson,
                                     ProductRepository productRepository, SeckillOrderRepository orderRepository,
                                     SeckillService seckillService, SeckillMetricsService metricsService) {
        this.redis = redis;
        this.redisson = redisson;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.seckillService = seckillService;
        this.metricsService = metricsService;
    }

    // ==================== 1. 排队资格票据化 ====================

    /**
     * 生成购买资格票据（带TTL），被叫号用户获得限时购买资格
     * @param productId 商品ID
     * @param userId 用户ID
     * @param ttlMinutes 票据有效期（分钟）
     * @return 票据信息
     */
    public Map<String, Object> issuePurchaseTicket(Long productId, Long userId, int ttlMinutes) {
        Map<String, Object> result = new HashMap<>();
        RLock lock = redisson.getLock(RedisKey.queueLock(productId));
        try {
            if (!lock.tryLock(3, 10, TimeUnit.SECONDS)) {
                result.put("success", false);
                result.put("message", "系统繁忙，请重试");
                return result;
            }

            // 检查用户是否已在processing中（已被叫号）
            String processingKey = RedisKey.queueProcessing(productId);
            Boolean inProcessing = redis.opsForSet().isMember(processingKey, String.valueOf(userId));
            if (!Boolean.TRUE.equals(inProcessing)) {
                result.put("success", false);
                result.put("message", "您还未被叫到号，无法获得购买资格");
                return result;
            }

            // 生成票据
            String ticketKey = RedisKey.queueTicket(productId, userId);
            String ticketId = UUID.randomUUID().toString().substring(0, 16);
            long expireAt = System.currentTimeMillis() + (ttlMinutes * 60 * 1000L);

            // 存储票据信息
            Map<String, String> ticketData = new HashMap<>();
            ticketData.put("ticketId", ticketId);
            ticketData.put("productId", String.valueOf(productId));
            ticketData.put("userId", String.valueOf(userId));
            ticketData.put("issuedAt", String.valueOf(System.currentTimeMillis()));
            ticketData.put("expireAt", String.valueOf(expireAt));
            ticketData.put("batch", getCurrentTicketBatch(productId));

            redis.opsForHash().putAll(ticketKey, ticketData);
            redis.expire(ticketKey, ttlMinutes, TimeUnit.MINUTES);

            // 从processing中移除，避免重复使用资格
            redis.opsForSet().remove(processingKey, String.valueOf(userId));

            result.put("success", true);
            result.put("ticketId", ticketId);
            result.put("expireAt", expireAt);
            result.put("ttlMinutes", ttlMinutes);
            result.put("message", "获得购买资格，请在 " + ttlMinutes + " 分钟内完成购买");
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "生成票据失败：" + e.getMessage());
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock();
        }
        return result;
    }

    /**
     * 使用票据购买
     */
    public Map<String, Object> purchaseWithTicket(Long productId, Long userId, String ticketId) {
        Map<String, Object> result = new HashMap<>();
        String ticketKey = RedisKey.queueTicket(productId, userId);

        try {
            // 验证票据
            Map<Object, Object> ticketData = redis.opsForHash().entries(ticketKey);
            if (ticketData == null || ticketData.isEmpty()) {
                result.put("success", false);
                result.put("message", "购买资格已过期或无效，请重新排队");
                return result;
            }

            String storedTicketId = (String) ticketData.get("ticketId");
            if (!ticketId.equals(storedTicketId)) {
                result.put("success", false);
                result.put("message", "无效的票据");
                return result;
            }

            // 检查是否过期
            long expireAt = Long.parseLong((String) ticketData.get("expireAt"));
            if (System.currentTimeMillis() > expireAt) {
                redis.delete(ticketKey);
                result.put("success", false);
                result.put("message", "购买资格已过期，请重新排队");
                return result;
            }

            // 执行购买
            SeckillService.SeckillResult sr = seckillService.trySeckill(userId, productId, 1);
            if (sr.success) {
                // 购买成功，删除票据
                redis.delete(ticketKey);
                result.put("success", true);
                result.put("message", sr.message != null ? sr.message : "购买成功");
            } else {
                result.put("success", false);
                result.put("message", sr.message != null ? sr.message : "购买失败");
            }
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "购买异常：" + e.getMessage());
        }
        return result;
    }

    /**
     * 查询票据状态
     */
    public Map<String, Object> getTicketStatus(Long productId, Long userId) {
        Map<String, Object> status = new HashMap<>();
        String ticketKey = RedisKey.queueTicket(productId, userId);

        try {
            Map<Object, Object> ticketData = redis.opsForHash().entries(ticketKey);
            if (ticketData == null || ticketData.isEmpty()) {
                status.put("hasTicket", false);
                return status;
            }

            long expireAt = Long.parseLong((String) ticketData.get("expireAt"));
            long now = System.currentTimeMillis();
            int remainingSeconds = (int) ((expireAt - now) / 1000);

            status.put("hasTicket", true);
            status.put("ticketId", ticketData.get("ticketId"));
            status.put("expireAt", expireAt);
            status.put("remainingSeconds", Math.max(0, remainingSeconds));
            status.put("expired", now > expireAt);
        } catch (Exception e) {
            status.put("hasTicket", false);
        }
        return status;
    }

    private String getCurrentTicketBatch(Long productId) {
        String batchKey = RedisKey.queueTicketBatch(productId);
        String batch = redis.opsForValue().get(batchKey);
        if (batch == null) {
            batch = "1";
            redis.opsForValue().set(batchKey, batch);
        }
        return batch;
    }

    // ==================== 2. 售罄候补机制 ====================

    /**
     * 加入候补队列（秒杀失败或库存不足时）
     * @param productId 商品ID
     * @param userId 用户ID
     * @param maxWaitList 最大候补人数
     */
    public Map<String, Object> joinWaitlist(Long productId, Long userId, Integer maxWaitList) {
        Map<String, Object> result = new HashMap<>();
        RLock lock = redisson.getLock(RedisKey.waitlistLock(productId));
        try {
            if (!lock.tryLock(3, 10, TimeUnit.SECONDS)) {
                result.put("success", false);
                result.put("message", "系统繁忙");
                return result;
            }

            // 检查是否已在候补队列
            String queueKey = RedisKey.waitlistQueue(productId);
            Double score = redis.opsForZSet().score(queueKey, String.valueOf(userId));
            if (score != null) {
                Long rank = redis.opsForZSet().rank(queueKey, String.valueOf(userId));
                result.put("success", true);
                result.put("alreadyInWaitlist", true);
                result.put("position", rank != null ? rank + 1 : 1);
                result.put("message", "您已在候补队列中");
                return result;
            }

            // 检查候补队列是否已满
            Long currentSize = redis.opsForZSet().size(queueKey);
            int maxSize = maxWaitList != null && maxWaitList > 0 ? maxWaitList : 100;
            if (currentSize != null && currentSize >= maxSize) {
                result.put("success", false);
                result.put("message", "候补队列已满，请稍后重试");
                return result;
            }

            // 加入候补队列
            double timestamp = System.currentTimeMillis();
            redis.opsForZSet().add(queueKey, String.valueOf(userId), timestamp);
            redis.expire(queueKey, 24, TimeUnit.HOURS);

            // 记录用户候补状态
            String statusKey = RedisKey.waitlistUserStatus(productId, userId);
            redis.opsForValue().set(statusKey, "WAITING");
            redis.expire(statusKey, 24, TimeUnit.HOURS);

            Long position = redis.opsForZSet().rank(queueKey, String.valueOf(userId));
            Long total = redis.opsForZSet().size(queueKey);

            result.put("success", true);
            result.put("position", position != null ? position + 1 : 1);
            result.put("totalWaitlist", total != null ? total : 1);
            result.put("message", "加入候补队列成功，当前排位 " + (position != null ? position + 1 : 1));
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "加入候补失败：" + e.getMessage());
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock();
        }
        return result;
    }

    /**
     * 离开候补队列
     */
    public Map<String, Object> leaveWaitlist(Long productId, Long userId) {
        Map<String, Object> result = new HashMap<>();
        try {
            String queueKey = RedisKey.waitlistQueue(productId);
            redis.opsForZSet().remove(queueKey, String.valueOf(userId));

            String statusKey = RedisKey.waitlistUserStatus(productId, userId);
            redis.delete(statusKey);

            result.put("success", true);
            result.put("message", "已离开候补队列");
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "操作失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 获取候补状态
     */
    public Map<String, Object> getWaitlistStatus(Long productId, Long userId) {
        Map<String, Object> status = new HashMap<>();
        try {
            String queueKey = RedisKey.waitlistQueue(productId);
            Long position = redis.opsForZSet().rank(queueKey, String.valueOf(userId));
            Long total = redis.opsForZSet().size(queueKey);

            if (position == null) {
                status.put("inWaitlist", false);
                status.put("totalWaitlist", total != null ? total : 0);
            } else {
                status.put("inWaitlist", true);
                status.put("position", position + 1);
                status.put("totalWaitlist", total != null ? total : 0);
                status.put("estimatedWait", position * 30); // 预估每人30秒
            }
        } catch (Exception e) {
            status.put("inWaitlist", false);
        }
        return status;
    }

    /**
     * 处理候补队列（当库存释放或订单取消时调用）
     * @param productId 商品ID
     * @param availableStock 可用库存数量
     * @return 处理结果
     */
    public Map<String, Object> processWaitlist(Long productId, int availableStock) {
        Map<String, Object> result = new HashMap<>();
        RLock lock = redisson.getLock(RedisKey.waitlistLock(productId));
        try {
            if (!lock.tryLock(3, 10, TimeUnit.SECONDS)) {
                result.put("success", false);
                result.put("message", "获取锁失败");
                return result;
            }

            String queueKey = RedisKey.waitlistQueue(productId);
            Set<String> candidates = redis.opsForZSet().range(queueKey, 0, availableStock - 1);

            if (candidates == null || candidates.isEmpty()) {
                result.put("success", true);
                result.put("processedCount", 0);
                result.put("message", "无候补用户");
                return result;
            }

            List<Map<String, Object>> processed = new ArrayList<>();
            int successCount = 0;

            for (String userIdStr : candidates) {
                Long userId = Long.parseLong(userIdStr);
                // 尝试为候补用户创建订单
                SeckillService.SeckillResult sr = seckillService.trySeckill(userId, productId, 1);
                if (sr.success) {
                    // 购买成功，从候补队列移除
                    redis.opsForZSet().remove(queueKey, userIdStr);
                    redis.delete(RedisKey.waitlistUserStatus(productId, userId));
                    successCount++;
                    Map<String, Object> item = new HashMap<>();
                    item.put("userId", userId);
                    item.put("status", "SUCCESS");
                    processed.add(item);
                } else {
                    // 购买失败，可能是库存不足或已被抢购
                    Map<String, Object> item = new HashMap<>();
                    item.put("userId", userId);
                    item.put("status", "FAILED");
                    item.put("reason", sr.message);
                    processed.add(item);
                    // 不移除，让用户继续候补
                }
            }

            result.put("success", true);
            result.put("processedCount", candidates.size());
            result.put("successCount", successCount);
            result.put("details", processed);
            result.put("message", "处理候补 " + candidates.size() + " 人，成功 " + successCount + " 人");
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "处理失败：" + e.getMessage());
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock();
        }
        return result;
    }

    public void onStockReturned(Long productId, int quantity) {
        if (productId == null || quantity <= 0) {
            return;
        }
        try {
            processWaitlist(productId, quantity);
        } catch (Exception ignored) {
        }
    }

    // ==================== 3. AI 动态定价 ====================

    /**
     * 记录抢购热度（每次秒杀请求调用）
     */
    public void recordHeat(Long productId) {
        try {
            String heatKey = RedisKey.priceHeatCounter(productId);
            redis.opsForValue().increment(heatKey);
            redis.expire(heatKey, 5, TimeUnit.MINUTES);
        } catch (Exception ignored) {}
    }

    /**
     * 获取动态价格
     * @param productId 商品ID
     * @return 动态价格信息
     */
    public Map<String, Object> getDynamicPrice(Long productId) {
        Map<String, Object> result = new HashMap<>();
        try {
            Optional<Product> opt = productRepository.findById(productId);
            if (opt.isEmpty()) {
                result.put("error", "商品不存在");
                return result;
            }
            Product product = opt.get();
            Long originalPrice = product.getSeckillPrice() != null ? product.getSeckillPrice() : 0L;

            // 获取热度
            String heatKey = RedisKey.priceHeatCounter(productId);
            String heatStr = redis.opsForValue().get(heatKey);
            long heat = heatStr != null ? Long.parseLong(heatStr) : 0;

            // 获取当前动态价格
            String dynamicKey = RedisKey.dynamicPrice(productId);
            String dynamicStr = redis.opsForValue().get(dynamicKey);

            long dynamicPrice;
            if (dynamicStr != null) {
                dynamicPrice = Long.parseLong(dynamicStr);
            } else {
                dynamicPrice = originalPrice;
            }

            // 计算价格趋势
            String trend = "stable";
            if (heat > 100) trend = "hot";
            else if (heat > 50) trend = "rising";
            else if (heat < 10) trend = "falling";

            result.put("productId", productId);
            result.put("originalPrice", originalPrice);
            result.put("dynamicPrice", dynamicPrice);
            result.put("heat", heat);
            result.put("trend", trend);
            result.put("discountRate", originalPrice > 0 ? (int) ((dynamicPrice * 100) / originalPrice) : 100);
        } catch (Exception e) {
            result.put("error", e.getMessage());
        }
        return result;
    }

    /**
     * AI 智能调价（根据热度自动调整）
     * @param productId 商品ID
     * @param maxAdjustmentPercent 最大调价幅度（百分比）
     * @return 调价结果
     */
    public Map<String, Object> aiAdjustPrice(Long productId, Integer maxAdjustmentPercent) {
        Map<String, Object> result = new HashMap<>();
        RLock lock = redisson.getLock("lock:price:" + productId);
        try {
            if (!lock.tryLock(3, 5, TimeUnit.SECONDS)) {
                result.put("success", false);
                result.put("message", "调价锁获取失败");
                return result;
            }

            Optional<Product> opt = productRepository.findById(productId);
            if (opt.isEmpty()) {
                result.put("success", false);
                result.put("message", "商品不存在");
                return result;
            }
            Product product = opt.get();

            Long basePrice = product.getSeckillPrice() != null ? product.getSeckillPrice() : 0L;
            if (basePrice <= 0) {
                result.put("success", false);
                result.put("message", "商品无有效价格");
                return result;
            }

            // 获取热度
            String heatKey = RedisKey.priceHeatCounter(productId);
            String heatStr = redis.opsForValue().get(heatKey);
            long heat = heatStr != null ? Long.parseLong(heatStr) : 0;

            int maxAdj = maxAdjustmentPercent != null && maxAdjustmentPercent > 0 ? maxAdjustmentPercent : 20;

            // AI 调价算法
            long newPrice = basePrice;
            String reason;
            if (heat >= 200) {
                // 极高热度，价格上浮 maxAdj%
                newPrice = basePrice + (basePrice * maxAdj / 100);
                reason = "抢购热度极高，上浮 " + maxAdj + "%";
            } else if (heat >= 100) {
                // 高热度，价格上浮 maxAdj/2%
                int adj = maxAdj / 2;
                newPrice = basePrice + (basePrice * adj / 100);
                reason = "抢购热度较高，上浮 " + adj + "%";
            } else if (heat <= 10) {
                // 低热度，价格下调 10%
                newPrice = basePrice - (basePrice * 10 / 100);
                reason = "抢购热度低，下调 10%促销";
            } else {
                reason = "热度正常，保持原价";
            }

            // 保存动态价格
            String dynamicKey = RedisKey.dynamicPrice(productId);
            redis.opsForValue().set(dynamicKey, String.valueOf(newPrice));
            redis.expire(dynamicKey, 10, TimeUnit.MINUTES);

            // 更新时间
            redis.opsForValue().set(RedisKey.priceLastUpdate(productId), String.valueOf(System.currentTimeMillis()));

            result.put("success", true);
            result.put("basePrice", basePrice);
            result.put("newPrice", newPrice);
            result.put("heat", heat);
            result.put("reason", reason);
            result.put("message", "AI调价完成：" + reason);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "调价失败：" + e.getMessage());
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock();
        }
        return result;
    }

    // ==================== 4. 库存分批脉冲释放 ====================

    /**
     * 配置库存分批释放
     * @param productId 商品ID
     * @param totalStock 总库存
     * @param batchSize 每批数量
     * @param intervalSeconds 批次间隔（秒）
     */
    public Map<String, Object> configureBatchRelease(Long productId, int totalStock, int batchSize, int intervalSeconds) {
        Map<String, Object> result = new HashMap<>();
        try {
            // 初始库存设为0
            Optional<Product> opt = productRepository.findById(productId);
            if (opt.isEmpty()) {
                result.put("success", false);
                result.put("message", "商品不存在");
                return result;
            }
            Product product = opt.get();
            product.setStock(0);
            productRepository.save(product);
            redis.opsForValue().set(RedisKey.stock(productId), "0");

            // 记录待释放库存
            redis.opsForValue().set(RedisKey.stockPendingRelease(productId), String.valueOf(totalStock));

            // 设置第一批释放时间
            long nextRelease = System.currentTimeMillis() + (intervalSeconds * 1000L);
            redis.opsForValue().set(RedisKey.stockNextReleaseTime(productId), String.valueOf(nextRelease));

            // 保存配置
            Map<String, String> config = new HashMap<>();
            config.put("batchSize", String.valueOf(batchSize));
            config.put("intervalSeconds", String.valueOf(intervalSeconds));
            config.put("totalStock", String.valueOf(totalStock));
            config.put("releasedCount", "0");
            config.put("batchCount", String.valueOf((int) Math.ceil((double) totalStock / batchSize)));
            redis.opsForHash().putAll(RedisKey.stockReleasedBatches(productId), config);
            redis.expire(RedisKey.stockReleasedBatches(productId), 2, TimeUnit.HOURS);

            result.put("success", true);
            result.put("message", "已配置分批释放，共 " + config.get("batchCount") + " 批，每批 " + batchSize + " 件");
            result.put("totalStock", totalStock);
            result.put("batchSize", batchSize);
            result.put("batchCount", Integer.parseInt(config.get("batchCount")));
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "配置失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 释放下一批库存（手动或定时调用）
     */
    public Map<String, Object> releaseNextBatch(Long productId) {
        Map<String, Object> result = new HashMap<>();
        RLock lock = redisson.getLock("lock:stock:release:" + productId);
        try {
            if (!lock.tryLock(3, 10, TimeUnit.SECONDS)) {
                result.put("success", false);
                result.put("message", "系统繁忙");
                return result;
            }

            // 获取配置
            Map<Object, Object> config = redis.opsForHash().entries(RedisKey.stockReleasedBatches(productId));
            if (config == null || config.isEmpty()) {
                result.put("success", false);
                result.put("message", "未配置分批释放");
                return result;
            }

            int batchSize = Integer.parseInt((String) config.get("batchSize"));
            int intervalSeconds = Integer.parseInt((String) config.get("intervalSeconds"));
            int totalStock = Integer.parseInt((String) config.get("totalStock"));
            int releasedCount = Integer.parseInt((String) config.get("releasedCount"));

            // 获取待释放库存
            String pendingKey = RedisKey.stockPendingRelease(productId);
            String pendingStr = redis.opsForValue().get(pendingKey);
            int pending = pendingStr != null ? Integer.parseInt(pendingStr) : 0;

            if (pending <= 0) {
                result.put("success", true);
                result.put("message", "所有库存已释放完毕");
                result.put("allReleased", true);
                return result;
            }

            // 计算本次释放数量
            int releaseCount = Math.min(batchSize, pending);

            // 更新数据库库存
            Optional<Product> opt = productRepository.findById(productId);
            if (opt.isPresent()) {
                Product p = opt.get();
                p.setStock(p.getStock() != null ? p.getStock() + releaseCount : releaseCount);
                productRepository.save(p);
            }

            // 更新Redis库存
            String stockKey = RedisKey.stock(productId);
            String currentStock = redis.opsForValue().get(stockKey);
            int newStock = (currentStock != null ? Integer.parseInt(currentStock) : 0) + releaseCount;
            redis.opsForValue().set(stockKey, String.valueOf(newStock));

            // 更新待释放库存
            int newPending = pending - releaseCount;
            if (newPending > 0) {
                redis.opsForValue().set(pendingKey, String.valueOf(newPending));
                // 设置下一批释放时间
                long nextRelease = System.currentTimeMillis() + (intervalSeconds * 1000L);
                redis.opsForValue().set(RedisKey.stockNextReleaseTime(productId), String.valueOf(nextRelease));
            } else {
                redis.delete(pendingKey);
                redis.delete(RedisKey.stockNextReleaseTime(productId));
            }

            // 更新配置
            int newReleasedCount = releasedCount + releaseCount;
            redis.opsForHash().put(RedisKey.stockReleasedBatches(productId), "releasedCount", String.valueOf(newReleasedCount));

            // 处理候补队列
            Map<String, Object> waitlistResult = processWaitlist(productId, releaseCount);

            result.put("success", true);
            result.put("releasedCount", releaseCount);
            result.put("remainingPending", newPending);
            result.put("currentStock", newStock);
            result.put("totalReleased", newReleasedCount);
            result.put("waitlistProcessed", waitlistResult);
            result.put("allReleased", newPending <= 0);
            result.put("nextBatchTime", newPending > 0 ? System.currentTimeMillis() + (intervalSeconds * 1000L) : null);
            result.put("message", "第 " + ((newReleasedCount + batchSize - 1) / batchSize) + " 批库存释放 " + releaseCount + " 件");
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "释放失败：" + e.getMessage());
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock();
        }
        return result;
    }

    /**
     * 获取分批释放状态
     */
    public Map<String, Object> getBatchReleaseStatus(Long productId) {
        Map<String, Object> status = new HashMap<>();
        try {
            Map<Object, Object> config = redis.opsForHash().entries(RedisKey.stockReleasedBatches(productId));
            if (config == null || config.isEmpty()) {
                status.put("configured", false);
                return status;
            }

            int totalStock = Integer.parseInt((String) config.get("totalStock"));
            int releasedCount = Integer.parseInt((String) config.get("releasedCount"));
            int batchSize = Integer.parseInt((String) config.get("batchSize"));
            int batchCount = Integer.parseInt((String) config.get("batchCount"));

            String pendingStr = redis.opsForValue().get(RedisKey.stockPendingRelease(productId));
            int pending = pendingStr != null ? Integer.parseInt(pendingStr) : 0;

            String nextTimeStr = redis.opsForValue().get(RedisKey.stockNextReleaseTime(productId));
            Long nextTime = nextTimeStr != null ? Long.parseLong(nextTimeStr) : null;

            status.put("configured", true);
            status.put("totalStock", totalStock);
            status.put("releasedCount", releasedCount);
            status.put("pendingCount", pending);
            status.put("batchSize", batchSize);
            status.put("batchCount", batchCount);
            status.put("currentBatch", (releasedCount / batchSize) + 1);
            status.put("progressPercent", totalStock > 0 ? (int) ((releasedCount * 100) / totalStock) : 0);
            status.put("nextReleaseTime", nextTime);
            status.put("allReleased", pending <= 0);
        } catch (Exception e) {
            status.put("configured", false);
            status.put("error", e.getMessage());
        }
        return status;
    }

    /**
     * 自动释放检查（定时任务调用）
     * @return 本次释放的商品列表
     */
    public List<Map<String, Object>> autoReleaseCheck() {
        List<Map<String, Object>> released = new ArrayList<>();
        try {
            // 扫描所有配置了分批释放的商品（通过 keys 扫描待释放库存 key）
            Set<String> keys = redis.keys(RedisKey.stockPendingRelease(null).replace(":null", ":*"));
            if (keys == null || keys.isEmpty()) return released;

            long now = System.currentTimeMillis();
            for (String key : keys) {
                try {
                    // 解析 productId
                    String[] parts = key.split(":");
                    if (parts.length < 3) continue;
                    Long productId = Long.parseLong(parts[parts.length - 1]);

                    String nextTimeStr = redis.opsForValue().get(RedisKey.stockNextReleaseTime(productId));
                    if (nextTimeStr == null) continue;

                    long nextTime = Long.parseLong(nextTimeStr);
                    if (now >= nextTime) {
                        // 到时间了，释放下一批
                        Map<String, Object> result = releaseNextBatch(productId);
                        result.put("productId", productId);
                        result.put("autoReleased", true);
                        released.add(result);
                    }
                } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            // 扫描异常
        }
        return released;
    }
}
