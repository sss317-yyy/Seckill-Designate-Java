package com.example.seckill.consumer;

import com.example.seckill.constant.QueueConstant;
import com.example.seckill.constant.RedisKey;
import com.example.seckill.entity.Product;
import com.example.seckill.entity.SeckillOrder;
import com.example.seckill.repository.ProductRepository;
import com.example.seckill.repository.SeckillOrderRepository;
import com.example.seckill.service.SeckillMetricsService;
import com.example.seckill.service.SeckillService;
import com.example.seckill.service.InventoryService;
import com.example.seckill.util.SnowflakeIdGenerator;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.TimeUnit;

/**
 * 秒杀异步下单：监听 MQ，生成订单、扣减 MySQL 库存，并设置订单 30 分钟过期键。
 */
@Component
public class SeckillOrderConsumer {

    private final SeckillOrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final SnowflakeIdGenerator snowflake;
    private final StringRedisTemplate redis;
    private final SeckillMetricsService metricsService;
    private final InventoryService inventoryService;

    public SeckillOrderConsumer(SeckillOrderRepository orderRepository, ProductRepository productRepository,
                                 SnowflakeIdGenerator snowflake, StringRedisTemplate redis,
                                 SeckillMetricsService metricsService, InventoryService inventoryService) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.snowflake = snowflake;
        this.redis = redis;
        this.metricsService = metricsService;
        this.inventoryService = inventoryService;
    }

    @RabbitListener(queues = QueueConstant.SECKILL_QUEUE)
    @Transactional
    public void handle(SeckillService.SeckillMessage msg) {
        if (msg == null || msg.userId == null || msg.productId == null) return;
        int quantity = msg.quantity != null && msg.quantity > 0 ? msg.quantity : 1;
        long totalAmount = (msg.unitPrice != null ? msg.unitPrice : 0L) * quantity;
        Product product = productRepository.findById(msg.productId).orElse(null);
        if (product == null) return;
        if (product.getStock() == null || product.getStock() < quantity) {
            returnStockToRedis(msg.productId, quantity);
            return;
        }
        int updated = productRepository.decreaseStock(msg.productId, quantity);
        if (updated == 0) {
            returnStockToRedis(msg.productId, quantity);
            return;
        }
        String orderNo = snowflake.nextIdStr();
        SeckillOrder order = new SeckillOrder();
        order.setOrderNo(orderNo);
        order.setUserId(msg.userId);
        order.setProductId(msg.productId);
        order.setQuantity(quantity);
        order.setTotalAmount(totalAmount);
        order.setPayStatus("PENDING");
        orderRepository.save(order);
        metricsService.recordSold(msg.productId, quantity);
        // 下单后检查库存预警与自动补货（异步链路）
        inventoryService.checkAndRestockIfNeeded(msg.productId);
        redis.opsForValue().set(RedisKey.orderExpire(orderNo), "1", RedisKey.ORDER_EXPIRE_SECONDS, TimeUnit.SECONDS);
    }

    private void returnStockToRedis(Long productId, int quantity) {
        String key = RedisKey.stock(productId);
        redis.opsForValue().increment(key, quantity);
    }
}
