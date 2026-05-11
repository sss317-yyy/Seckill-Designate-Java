package com.example.seckill.service;

import com.example.seckill.constant.RedisKey;
import com.example.seckill.entity.Product;
import com.example.seckill.repository.ProductRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 库存预警与自动补货：阈值与补货数量配置存 Redis，实际库存变更落库。
 */
@Service
public class InventoryService {

    private final ProductRepository productRepository;
    private final StringRedisTemplate redis;

    public InventoryService(ProductRepository productRepository,
                            StringRedisTemplate redis) {
        this.productRepository = productRepository;
        this.redis = redis;
    }

    /**
     * 配置指定商品的低库存阈值与自动补货数量（均为非负，0 表示不启用）。
     */
    public void configure(Long productId, Integer lowStockThreshold, Integer restockQuantity) {
        if (productId == null) return;
        int threshold = lowStockThreshold != null && lowStockThreshold > 0 ? lowStockThreshold : 0;
        int restock = restockQuantity != null && restockQuantity > 0 ? restockQuantity : 0;
        try {
            redis.opsForValue().set(RedisKey.inventoryLowStock(productId), String.valueOf(threshold));
            redis.opsForValue().set(RedisKey.inventoryRestockQuantity(productId), String.valueOf(restock));
        } catch (Exception ignored) {}
    }

    public InventoryConfig getConfig(Long productId) {
        InventoryConfig cfg = new InventoryConfig();
        cfg.productId = productId;
        try {
            String low = redis.opsForValue().get(RedisKey.inventoryLowStock(productId));
            String qty = redis.opsForValue().get(RedisKey.inventoryRestockQuantity(productId));
            cfg.lowStockThreshold = low != null ? Integer.parseInt(low) : 0;
            cfg.restockQuantity = qty != null ? Integer.parseInt(qty) : 0;
        } catch (Exception e) {
            cfg.lowStockThreshold = 0;
            cfg.restockQuantity = 0;
        }
        return cfg;
    }

    /**
     * 下单成功后调用：检查当前库存是否低于阈值，若开启自动补货则执行一次补货并刷新缓存。
     */
    @Transactional
    public void checkAndRestockIfNeeded(Long productId) {
        if (productId == null) return;
        InventoryConfig cfg = getConfig(productId);
        if (cfg.lowStockThreshold <= 0 || cfg.restockQuantity <= 0) {
            return;
        }
        Product product = productRepository.findById(productId).orElse(null);
        if (product == null || product.getStock() == null) return;
        int current = product.getStock();
        if (current > cfg.lowStockThreshold) return;
        int updated = productRepository.increaseStock(productId, cfg.restockQuantity);
        if (updated > 0) {
            try {
                // 同步更新 Redis 库存缓存
                redis.opsForValue().set(RedisKey.stock(productId),
                        String.valueOf(current + cfg.restockQuantity));
            } catch (Exception ignored) {}
        }
    }

    public static class InventoryConfig {
        public Long productId;
        public Integer lowStockThreshold;
        public Integer restockQuantity;
    }
}

