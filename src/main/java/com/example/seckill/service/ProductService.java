package com.example.seckill.service;

import com.example.seckill.constant.RedisKey;
import com.example.seckill.entity.Product;
import com.example.seckill.repository.ProductRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * 商品服务：Redis 可用时走缓存，不可用时直接查库。
 */
@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final StringRedisTemplate redis;
    private final SeckillMetricsService metricsService;

    public ProductService(ProductRepository productRepository, StringRedisTemplate redis,
                          SeckillMetricsService metricsService) {
        this.productRepository = productRepository;
        this.redis = redis;
        this.metricsService = metricsService;
    }

    public List<Product> listOnSale() {
        return productRepository.findByStatus(1);
    }

    public Optional<Product> getById(Long id) {
        return productRepository.findById(id);
    }

    public Optional<Product> getByIdWithCache(Long id) {
        try {
            String key = RedisKey.product(id);
            String json = redis.opsForValue().get(key);
            if (json != null && !json.isEmpty()) {
                Optional<Product> cached = parseProduct(json);
                if (cached.isPresent()) {
                    metricsService.recordCacheHit();
                    return cached;
                }
            }
        } catch (Exception ignored) {}
        metricsService.recordCacheMiss();
        Optional<Product> opt = productRepository.findById(id);
        opt.ifPresent(this::tryCacheProduct);
        return opt;
    }

    public void warmUpProductCache(Long productId) {
        productRepository.findById(productId).ifPresent(p -> {
            tryCacheProduct(p);
            try {
                redis.opsForValue().set(RedisKey.stock(productId), String.valueOf(p.getStock()),
                        RedisKey.PRODUCT_CACHE_SECONDS, TimeUnit.SECONDS);
            } catch (Exception ignored) {}
        });
    }

    public void refreshProductCache(Long productId) {
        productRepository.findById(productId).ifPresent(p -> {
            tryCacheProduct(p);
            try {
                redis.opsForValue().set(RedisKey.stock(productId), String.valueOf(p.getStock()),
                        RedisKey.PRODUCT_CACHE_SECONDS, TimeUnit.SECONDS);
            } catch (Exception ignored) {}
        });
    }

    private void tryCacheProduct(Product p) {
        try {
            String key = RedisKey.product(p.getId());
            String json = toJson(p);
            redis.opsForValue().set(key, json, RedisKey.PRODUCT_CACHE_SECONDS, TimeUnit.SECONDS);
            redis.opsForValue().set(RedisKey.stock(p.getId()), String.valueOf(p.getStock()),
                    RedisKey.PRODUCT_CACHE_SECONDS, TimeUnit.SECONDS);
        } catch (Exception ignored) {}
    }

    @Transactional
    public Product save(Product product) {
        Product target = product.getId() != null
                ? productRepository.findById(product.getId()).orElseGet(Product::new)
                : new Product();

        if (product.getId() != null) target.setId(product.getId());
        if (product.getName() != null) target.setName(product.getName().trim());
        if (product.getDescription() != null) target.setDescription(normalizeText(product.getDescription()));
        if (product.getImageUrl() != null) target.setImageUrl(normalizeText(product.getImageUrl()));
        if (product.getCategoryId() != null) target.setCategoryId(product.getCategoryId());
        if (product.getStock() != null) target.setStock(product.getStock());
        if (product.getStatus() != null) target.setStatus(product.getStatus());
        if (product.getSeckillPrice() != null) target.setSeckillPrice(product.getSeckillPrice());
        if (product.getOriginalPrice() != null) target.setOriginalPrice(product.getOriginalPrice());
        if (product.getSeckillStartTime() != null) target.setSeckillStartTime(product.getSeckillStartTime());
        if (product.getSeckillEndTime() != null) target.setSeckillEndTime(product.getSeckillEndTime());

        normalizeSeckillWindow(target);

        Product saved = productRepository.save(target);
        refreshProductCache(saved.getId());
        return saved;
    }

    @Transactional
    public void deleteById(Long id) {
        productRepository.deleteById(id);
        try {
            redis.delete(RedisKey.product(id));
            redis.delete(RedisKey.stock(id));
        } catch (Exception ignored) {}
    }

    private static String toJson(Product p) {
        return String.format("{\"id\":%d,\"name\":\"%s\",\"description\":\"%s\",\"imageUrl\":\"%s\",\"stock\":%d,\"status\":%d,\"seckillPrice\":%d,\"originalPrice\":%d,\"seckillStartTime\":%d,\"seckillEndTime\":%d}",
                p.getId(), escape(p.getName()), escape(p.getDescription()), escape(p.getImageUrl()),
                p.getStock(), p.getStatus(),
                p.getSeckillPrice() != null ? p.getSeckillPrice() : 0,
                p.getOriginalPrice() != null ? p.getOriginalPrice() : 0,
                p.getSeckillStartTime() != null ? p.getSeckillStartTime().toEpochMilli() : 0,
                p.getSeckillEndTime() != null ? p.getSeckillEndTime().toEpochMilli() : 0);
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private Optional<Product> parseProduct(String json) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode node = mapper.readTree(json);
            Product p = new Product();
            p.setId(node.get("id").asLong());
            p.setName(node.get("name").asText());
            if (node.has("description")) p.setDescription(node.get("description").asText());
            if (node.has("imageUrl")) p.setImageUrl(node.get("imageUrl").asText());
            p.setStock(node.get("stock").asInt());
            p.setStatus(node.get("status").asInt());
            p.setSeckillPrice(node.get("seckillPrice").asLong());
            p.setOriginalPrice(node.get("originalPrice").asLong());
            if (node.has("seckillStartTime") && node.get("seckillStartTime").asLong() > 0) {
                p.setSeckillStartTime(Instant.ofEpochMilli(node.get("seckillStartTime").asLong()));
            }
            if (node.has("seckillEndTime") && node.get("seckillEndTime").asLong() > 0) {
                p.setSeckillEndTime(Instant.ofEpochMilli(node.get("seckillEndTime").asLong()));
            }
            return Optional.of(p);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private static String normalizeText(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static void normalizeSeckillWindow(Product product) {
        Instant now = Instant.now();
        Instant start = product.getSeckillStartTime();
        Instant end = product.getSeckillEndTime();

        if (start == null) start = now.minus(1, ChronoUnit.HOURS);
        if (end == null || !end.isAfter(now)) end = now.plus(30, ChronoUnit.DAYS);
        if (!end.isAfter(start)) end = start.plus(30, ChronoUnit.DAYS);

        product.setSeckillStartTime(start);
        product.setSeckillEndTime(end);
    }
}
