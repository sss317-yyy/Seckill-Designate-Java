package com.example.seckill.service;

import com.example.seckill.constant.RedisKey;
import com.example.seckill.constant.QueueConstant;
import com.example.seckill.entity.Product;
import com.example.seckill.entity.SeckillOrder;
import com.example.seckill.repository.ProductRepository;
import com.example.seckill.repository.SeckillOrderRepository;
import com.example.seckill.util.SnowflakeIdGenerator;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * 秒杀核心：优先走 Redis+MQ 高性能链路，不可用时自动降级为 MySQL 直接扣库存。
 * 整个 trySeckill 方法标记 @Transactional 保证 MySQL 操作在事务内。
 */
@Service
public class SeckillService {

    private final ProductRepository productRepository;
    private final SeckillOrderRepository orderRepository;
    private final SnowflakeIdGenerator snowflake;
    private final StringRedisTemplate redis;
    private final RedissonClient redisson;
    private final RabbitTemplate rabbitTemplate;
    private final SeckillMetricsService metricsService;
    private final RankingService rankingService;
    private final MonitoringService monitoringService;
    private final InventoryService inventoryService;
    private final ReservationService reservationService;

    public SeckillService(ProductRepository productRepository, SeckillOrderRepository orderRepository,
                          SnowflakeIdGenerator snowflake, StringRedisTemplate redis,
                          RedissonClient redisson, RabbitTemplate rabbitTemplate,
                          SeckillMetricsService metricsService, RankingService rankingService,
                          MonitoringService monitoringService, InventoryService inventoryService,
                          ReservationService reservationService) {
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.snowflake = snowflake;
        this.redis = redis;
        this.redisson = redisson;
        this.rabbitTemplate = rabbitTemplate;
        this.metricsService = metricsService;
        this.rankingService = rankingService;
        this.monitoringService = monitoringService;
        this.inventoryService = inventoryService;
        this.reservationService = reservationService;
    }

    @Transactional
    public SeckillResult trySeckill(Long userId, Long productId, Integer quantity) {
        if (userId == null || productId == null || quantity == null || quantity <= 0) {
            return SeckillResult.fail("参数错误");
        }

        Optional<Product> productOpt = productRepository.findById(productId);
        if (productOpt.isEmpty()) return SeckillResult.fail("商品不存在");
        Product product = productOpt.get();

        Instant now = Instant.now();
        if (product.getSeckillStartTime() != null && now.isBefore(product.getSeckillStartTime())) {
            return SeckillResult.fail("未到秒杀时间");
        }
        if (product.getSeckillEndTime() != null && now.isAfter(product.getSeckillEndTime())) {
            return SeckillResult.fail("秒杀已结束");
        }
        if (product.getStatus() == null || product.getStatus() != 1) {
            return SeckillResult.fail("商品已下架");
        }

        // 防重复：检查是否已有该商品的有效订单
        boolean alreadyOrdered = orderRepository.existsByUserIdAndProductIdAndPayStatusNot(userId, productId, "CANCELLED");
        if (alreadyOrdered) {
            return SeckillResult.fail("您已抢购过该商品，请到我的订单查看");
        }

        // 尝试 Redis 高性能链路
        if (isRedisAvailable()) {
            SeckillResult redisResult = trySeckillWithRedis(userId, productId, quantity, product);
            if (redisResult != null) return redisResult;
        }

        // Redis 不可用或链路异常：直接走 MySQL
        return createOrderDirect(userId, productId, quantity, product);
    }

    private SeckillResult trySeckillWithRedis(Long userId, Long productId, Integer quantity, Product product) {
        try {
            String doneKey = RedisKey.userSeckill(productId);
            Long added = redis.opsForSet().add(doneKey, String.valueOf(userId));
            if (added == null || added == 0) {
                return SeckillResult.fail("您已抢购过该商品");
            }
            redis.expire(doneKey, 24, TimeUnit.HOURS);

            RLock lock = redisson.getLock(RedisKey.stockLock(productId));
            try {
                if (!lock.tryLock(3, 10, TimeUnit.SECONDS)) {
                    redis.opsForSet().remove(doneKey, String.valueOf(userId));
                    return SeckillResult.fail("秒杀繁忙，请稍后重试");
                }
                String stockKey = RedisKey.stock(productId);
                String stockStr = redis.opsForValue().get(stockKey);
                long stock = stockStr != null ? Long.parseLong(stockStr) : product.getStock();
                if (stock <= 0 || stock - quantity < 0) {
                    redis.opsForSet().remove(doneKey, String.valueOf(userId));
                    return SeckillResult.fail("库存不足");
                }
                redis.opsForValue().set(stockKey, String.valueOf(stock - quantity), RedisKey.PRODUCT_CACHE_SECONDS, TimeUnit.SECONDS);

                // 尝试 MQ 异步下单
                try {
                    SeckillMessage msg = new SeckillMessage(userId, productId, quantity,
                            product.getSeckillPrice() != null ? product.getSeckillPrice() : 0L);
                    rabbitTemplate.convertAndSend(QueueConstant.SECKILL_EXCHANGE, QueueConstant.SECKILL_ROUTING_KEY, msg);
                    metricsService.recordSold(productId, quantity);
                    // 记录排行榜数据
                    rankingService.recordProductSale(productId, quantity);
                    rankingService.recordUserSeckill(userId);
                    // 记录监控数据
                    double amount = (product.getSeckillPrice() != null ? product.getSeckillPrice() : 0L) * quantity / 100.0;
                    monitoringService.recordSeckillSuccess(userId, productId, amount);
                    // 秒杀成功后清理该商品的预约记录
                    reservationService.clearReservation(userId, productId);
                    return SeckillResult.success("秒杀成功，请到我的订单查看");
                } catch (Exception mqEx) {
                    System.err.println("[Seckill] MQ不可用，直接创建订单: " + mqEx.getMessage());
                    return createOrderDirect(userId, productId, quantity, product);
                }
            } finally {
                if (lock.isHeldByCurrentThread()) lock.unlock();
            }
        } catch (Exception e) {
            System.err.println("[Seckill] Redis链路异常，降级MySQL: " + e.getMessage());
            return null;
        }
    }

    private SeckillResult createOrderDirect(Long userId, Long productId, Integer quantity, Product product) {
        try {
            int updated = productRepository.decreaseStock(productId, quantity);
            if (updated == 0) {
                return SeckillResult.fail("库存不足");
            }
            long unitPrice = product.getSeckillPrice() != null ? product.getSeckillPrice() : 0L;
            SeckillOrder order = new SeckillOrder();
            order.setOrderNo(snowflake.nextIdStr());
            order.setUserId(userId);
            order.setProductId(productId);
            order.setQuantity(quantity);
            order.setTotalAmount(unitPrice * quantity);
            order.setPayStatus("PENDING");
            orderRepository.save(order);
            metricsService.recordSold(productId, quantity);
            // 记录排行榜数据
            rankingService.recordProductSale(productId, quantity);
            rankingService.recordUserSeckill(userId);
            // 记录监控数据
            double amount = unitPrice * quantity / 100.0;
            monitoringService.recordSeckillSuccess(userId, productId, amount);
            // 检查库存预警与自动补货
            inventoryService.checkAndRestockIfNeeded(productId);
            return SeckillResult.success("秒杀成功，请到我的订单查看");
        } catch (Exception e) {
            System.err.println("[Seckill] 创建订单失败: " + e.getMessage());
            e.printStackTrace();
            return SeckillResult.fail("秒杀失败：" + e.getMessage());
        }
    }

    private boolean isRedisAvailable() {
        try {
            redis.getConnectionFactory().getConnection().close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static class SeckillResult {
        public boolean success;
        public String message;

        public static SeckillResult success(String msg) {
            SeckillResult r = new SeckillResult();
            r.success = true;
            r.message = msg;
            return r;
        }

        public static SeckillResult fail(String msg) {
            SeckillResult r = new SeckillResult();
            r.success = false;
            r.message = msg;
            return r;
        }
    }

    public static class SeckillMessage {
        public Long userId;
        public Long productId;
        public Integer quantity;
        public Long unitPrice;

        public SeckillMessage() {}
        public SeckillMessage(Long userId, Long productId, Integer quantity, Long unitPrice) {
            this.userId = userId;
            this.productId = productId;
            this.quantity = quantity;
            this.unitPrice = unitPrice;
        }
        public Long getUserId() { return userId; }
        public void setUserId(Long userId) { this.userId = userId; }
        public Long getProductId() { return productId; }
        public void setProductId(Long productId) { this.productId = productId; }
        public Integer getQuantity() { return quantity; }
        public void setQuantity(Integer quantity) { this.quantity = quantity; }
        public Long getUnitPrice() { return unitPrice; }
        public void setUnitPrice(Long unitPrice) { this.unitPrice = unitPrice; }
    }

    /**
     * 库存信息类 - 用于AI查询实时库存
     */
    public static class StockInfo {
        public int stock;
        public long price;

        public StockInfo(int stock, long price) {
            this.stock = stock;
            this.price = price;
        }
    }

    /**
     * 获取商品实时库存信息（供AI查询使用）
     * @param productId 商品ID
     * @return StockInfo 包含库存和价格
     */
    public StockInfo getStockInfo(Long productId) {
        // 优先从Redis获取实时库存
        String stockKey = RedisKey.stock(productId);
        String stockStr = redis.opsForValue().get(stockKey);

        int stock;
        if (stockStr != null) {
            stock = Integer.parseInt(stockStr);
        } else {
            // 降级从数据库获取
            Optional<Product> opt = productRepository.findById(productId);
            stock = opt.map(p -> p.getStock() != null ? p.getStock() : 0).orElse(0);
        }

        // 获取价格
        Optional<Product> opt = productRepository.findById(productId);
        long price = opt.map(p -> p.getSeckillPrice() != null ? p.getSeckillPrice() : 0L).orElse(0L);

        return new StockInfo(stock, price);
    }
}
