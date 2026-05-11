package com.example.seckill.controller;

import com.example.seckill.constant.RedisKey;
import com.example.seckill.entity.AuctionOrder;
import com.example.seckill.repository.ProductRepository;
import com.example.seckill.service.AuthService;
import com.example.seckill.service.AuctionService;
import com.example.seckill.service.ConcurrencyEnhanceService;
import com.example.seckill.service.OrderService;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 支付模块（简化）：模拟支付；超时取消通过 Redis 过期键 + 定时/事件处理（此处提供手动取消与返还库存）。
 */
@RestController
@RequestMapping("/api")
public class PaymentController {

    private final AuthService authService;
    private final OrderService orderService;
    private final AuctionService auctionService;
    private final ConcurrencyEnhanceService enhanceService;
    private final ProductRepository productRepository;
    private final StringRedisTemplate redis;
    private final RedissonClient redisson;

    public PaymentController(AuthService authService, OrderService orderService,
                             AuctionService auctionService, ConcurrencyEnhanceService enhanceService, ProductRepository productRepository,
                             StringRedisTemplate redis, RedissonClient redisson) {
        this.authService = authService;
        this.orderService = orderService;
        this.auctionService = auctionService;
        this.enhanceService = enhanceService;
        this.productRepository = productRepository;
        this.redis = redis;
        this.redisson = redisson;
    }

    /** 模拟支付：支持秒杀订单与竞价订单。body 可选 { "userCouponId": 123 }，仅秒杀订单可使用优惠券。 */
    @PostMapping("/orders/{orderNo}/pay")
    public ResponseEntity<?> mockPay(@RequestHeader(value = "Authorization", required = false) String authorization,
                                     @PathVariable String orderNo,
                                     @RequestBody(required = false) java.util.Map<String, Object> body) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        Object couponIdObj = body != null ? body.get("userCouponId") : null;
        Long userCouponId = couponIdObj instanceof Number ? ((Number) couponIdObj).longValue() : null;

        var seckillOpt = orderService.findByOrderNoAndUserId(orderNo, userId);
        if (seckillOpt.isPresent()) {
            if (userCouponId != null) {
                return orderService.payWithCoupon(orderNo, userId, userCouponId)
                        .map(o -> ResponseEntity.ok(Map.of("message", "支付成功", "payStatus", "PAID", "payAmount", o.getPayAmount() != null ? o.getPayAmount() : o.getTotalAmount())))
                        .orElse(ResponseEntity.badRequest().body(Map.of("error", "优惠券不可用或订单状态已变更")));
            }
            return orderService.updatePayStatus(orderNo, "PAID")
                    .map(o -> ResponseEntity.ok(Map.of("message", "支付成功", "payStatus", "PAID")))
                    .orElse(ResponseEntity.status(409).body(Map.of("error", "订单状态已变更")));
        }
        var auctionOpt = auctionService.findAuctionOrderByOrderNoAndUserId(orderNo, userId);
        if (auctionOpt.isPresent()) {
            return auctionService.updateAuctionOrderPayStatus(orderNo, "PAID")
                    .map(o -> ResponseEntity.ok(Map.of("message", "支付成功", "payStatus", "PAID")))
                    .orElse(ResponseEntity.status(409).body(Map.of("error", "订单状态已变更")));
        }
        return ResponseEntity.status(404).body(Map.of("error", "订单不存在"));
    }

    /** 取消订单并返还 Redis 库存（秒杀订单）；竞价订单仅更新状态 */
    @PostMapping("/orders/{orderNo}/cancel")
    public ResponseEntity<?> cancelOrder(@RequestHeader(value = "Authorization", required = false) String authorization,
                                         @PathVariable String orderNo) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        var orderOpt = orderService.findByOrderNoAndUserId(orderNo, userId);
        java.util.Optional<AuctionOrder> auctionOpt = orderOpt.isEmpty() ? auctionService.findAuctionOrderByOrderNoAndUserId(orderNo, userId) : java.util.Optional.empty();
        if (orderOpt.isEmpty() && auctionOpt.isEmpty()) return ResponseEntity.status(404).body(Map.of("error", "订单不存在"));
        if (auctionOpt.isPresent()) {
            var ao = auctionOpt.get();
            if ("PAID".equals(ao.getPayStatus())) return ResponseEntity.badRequest().body(Map.of("error", "已支付订单不能取消"));
            if ("CANCELLED".equals(ao.getPayStatus())) return ResponseEntity.ok(Map.of("message", "订单已取消"));
            auctionService.updateAuctionOrderPayStatus(orderNo, "CANCELLED");
            return ResponseEntity.ok(Map.of("message", "已取消"));
        }
        var order = orderOpt.get();
        if ("PAID".equals(order.getPayStatus())) {
            return ResponseEntity.badRequest().body(Map.of("error", "已支付订单不能取消"));
        }
        if ("CANCELLED".equals(order.getPayStatus())) {
            return ResponseEntity.ok(Map.of("message", "订单已取消"));
        }
        orderService.updatePayStatus(orderNo, "CANCELLED");
        Long productId = order.getProductId();
        int quantity = order.getQuantity() != null ? order.getQuantity() : 1;
        try {
            RLock lock = redisson.getLock(RedisKey.returnStockLock(productId));
            try {
                if (lock.tryLock(5, 10, TimeUnit.SECONDS)) {
                    try {
                        String stockKey = RedisKey.stock(productId);
                        redis.opsForValue().increment(stockKey, quantity);
                    } catch (Exception ignored) {}
                    productRepository.findById(productId).ifPresent(p -> {
                        p.setStock((p.getStock() == null ? 0 : p.getStock()) + quantity);
                        productRepository.save(p);
                    });
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                if (lock.isHeldByCurrentThread()) lock.unlock();
            }
            try { redis.delete(RedisKey.orderExpire(orderNo)); } catch (Exception ignored) {}
        } catch (Exception e) {
            productRepository.findById(productId).ifPresent(p -> {
                p.setStock((p.getStock() == null ? 0 : p.getStock()) + quantity);
                productRepository.save(p);
            });
        }
        enhanceService.onStockReturned(productId, quantity);
        return ResponseEntity.ok(Map.of("message", "已取消"));
    }
}
