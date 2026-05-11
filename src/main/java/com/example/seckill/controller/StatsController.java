package com.example.seckill.controller;

import com.example.seckill.entity.Product;
import com.example.seckill.entity.SeckillOrder;
import com.example.seckill.repository.ProductRepository;
import com.example.seckill.repository.SeckillOrderRepository;
import com.example.seckill.repository.UserRepository;
import com.example.seckill.service.AuthService;
import com.example.seckill.service.SeckillMetricsService;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
public class StatsController {

    private final AuthService authService;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final SeckillOrderRepository orderRepository;
    private final StringRedisTemplate redis;
    private final SeckillMetricsService metricsService;

    public StatsController(AuthService authService, UserRepository userRepository,
                           ProductRepository productRepository, SeckillOrderRepository orderRepository,
                           StringRedisTemplate redis, SeckillMetricsService metricsService) {
        this.authService = authService;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.redis = redis;
        this.metricsService = metricsService;
    }

    /** 管理员仪表盘统计数据 */
    @GetMapping("/admin/stats")
    public ResponseEntity<?> stats(@RequestHeader(value = "Authorization", required = false) String auth) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(auth))) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        long userCount = userRepository.count();
        long productCount = productRepository.count();
        List<SeckillOrder> allOrders = orderRepository.findAll();
        long orderCount = allOrders.size();
        long paidCount = allOrders.stream().filter(o -> "PAID".equals(o.getPayStatus())).count();
        long pendingCount = allOrders.stream().filter(o -> "PENDING".equals(o.getPayStatus())).count();
        long cancelledCount = allOrders.stream().filter(o -> "CANCELLED".equals(o.getPayStatus())).count();
        long totalRevenue = allOrders.stream().filter(o -> "PAID".equals(o.getPayStatus()))
                .mapToLong(o -> o.getTotalAmount() != null ? o.getTotalAmount() : 0).sum();
        long totalStock = productRepository.findByStatus(1).stream()
                .mapToLong(p -> p.getStock() != null ? p.getStock() : 0).sum();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userCount", userCount);
        data.put("productCount", productCount);
        data.put("orderCount", orderCount);
        data.put("paidCount", paidCount);
        data.put("pendingCount", pendingCount);
        data.put("cancelledCount", cancelledCount);
        data.put("totalRevenue", totalRevenue);
        data.put("totalStock", totalStock);
        return ResponseEntity.ok(data);
    }

    /** 系统健康检查（Redis / RabbitMQ / MySQL 状态） */
    @GetMapping("/admin/system-health")
    public ResponseEntity<?> health(@RequestHeader(value = "Authorization", required = false) String auth) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(auth))) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        Map<String, Object> health = new LinkedHashMap<>();
        health.put("mysql", checkMySQL());
        health.put("redis", checkRedis());
        health.put("rabbitmq", checkRabbitMQ());
        health.put("jvmMemory", getJvmMemory());
        health.put("uptime", ManagementFactory.getUptime());
        return ResponseEntity.ok(health);
    }

    /** 最近秒杀动态（公开，不需要登录） */
    @GetMapping("/seckill/recent")
    public ResponseEntity<?> recentSeckills() {
        List<SeckillOrder> orders = orderRepository.findAll()
                .stream().sorted(Comparator.comparing(SeckillOrder::getCreatedAt).reversed())
                .limit(20).collect(Collectors.toList());
        List<Map<String, Object>> result = orders.stream().map(o -> {
            Product p = productRepository.findById(o.getProductId()).orElse(null);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("orderNo", o.getOrderNo());
            m.put("productName", p != null ? p.getName() : "");
            m.put("quantity", o.getQuantity());
            m.put("totalAmount", o.getTotalAmount());
            m.put("payStatus", o.getPayStatus());
            m.put("createdAt", o.getCreatedAt() != null ? o.getCreatedAt().toString() : "");
            Long uid = o.getUserId();
            m.put("userId", uid);
            userRepository.findById(uid).ifPresent(u -> m.put("userHint",
                    u.getPhone().substring(0, 3) + "****" + u.getPhone().substring(7)));
            return m;
        }).collect(Collectors.toList());
        return ResponseEntity.ok(result);
    }

    /** 管理员：实时 QPS/成功数（最近 60 秒） */
    @GetMapping("/admin/metrics/realtime")
    public ResponseEntity<?> metricsRealtime(@RequestHeader(value = "Authorization", required = false) String auth) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(auth))) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        return ResponseEntity.ok(metricsService.getRealtimeMetrics());
    }

    /** 管理员：限流拒绝数 + 缓存命中率 */
    @GetMapping("/admin/metrics/overview")
    public ResponseEntity<?> metricsOverview(@RequestHeader(value = "Authorization", required = false) String auth) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(auth))) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("limitRejectCount", metricsService.getLimitRejectCount());
        m.put("cacheStats", metricsService.getCacheStats());
        return ResponseEntity.ok(m);
    }

    /** 商品搜索（含 soldCount） */
    @GetMapping("/products/search")
    public ResponseEntity<?> search(@RequestParam(defaultValue = "") String q) {
        List<Product> list = q.isBlank() ? productRepository.findByStatus(1)
                : productRepository.findByNameContaining(q.trim()).stream()
                .filter(p -> p.getStatus() != null && p.getStatus() == 1).collect(Collectors.toList());
        List<Map<String, Object>> result = list.stream().map(p -> toProductWithSold(p)).collect(Collectors.toList());
        return ResponseEntity.ok(result);
    }

    private Map<String, Object> checkMySQL() {
        Map<String, Object> m = new LinkedHashMap<>();
        try {
            userRepository.count();
            m.put("status", "UP");
        } catch (Exception e) {
            m.put("status", "DOWN");
            m.put("error", e.getMessage());
        }
        return m;
    }

    private Map<String, Object> checkRedis() {
        Map<String, Object> m = new LinkedHashMap<>();
        try {
            redis.getConnectionFactory().getConnection().close();
            m.put("status", "UP");
        } catch (Exception e) {
            m.put("status", "DOWN");
            m.put("error", e.getMessage());
        }
        return m;
    }

    private Map<String, Object> checkRabbitMQ() {
        Map<String, Object> m = new LinkedHashMap<>();
        try {
            java.net.Socket s = new java.net.Socket();
            s.connect(new java.net.InetSocketAddress("localhost", 5672), 1000);
            s.close();
            m.put("status", "UP");
        } catch (Exception e) {
            m.put("status", "DOWN");
            m.put("error", "Connection refused");
        }
        return m;
    }

    private Map<String, Object> getJvmMemory() {
        Runtime rt = Runtime.getRuntime();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalMB", rt.totalMemory() / (1024 * 1024));
        m.put("freeMB", rt.freeMemory() / (1024 * 1024));
        m.put("usedMB", (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024));
        m.put("maxMB", rt.maxMemory() / (1024 * 1024));
        return m;
    }

    private Map<String, Object> toProductWithSold(Product p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("name", p.getName());
        m.put("stock", p.getStock());
        m.put("status", p.getStatus());
        m.put("seckillPrice", p.getSeckillPrice());
        m.put("originalPrice", p.getOriginalPrice());
        m.put("seckillStartTime", p.getSeckillStartTime());
        m.put("seckillEndTime", p.getSeckillEndTime());
        m.put("createdAt", p.getCreatedAt());
        m.put("soldCount", metricsService.getSoldCount(p.getId()));
        return m;
    }

    private static class ManagementFactory {
        static long getUptime() {
            return java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime() / 1000;
        }
    }
}
