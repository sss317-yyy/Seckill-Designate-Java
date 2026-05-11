package com.example.seckill.controller;

import com.example.seckill.entity.Product;
import com.example.seckill.repository.ProductRepository;
import com.example.seckill.service.AuthService;
import com.example.seckill.service.SeckillService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * 并发压力测试接口 —— 模拟多用户同时秒杀，展示分布式锁 + 库存一致性。
 * 测试前若商品不在秒杀时间内，会临时设为当前有效，测试后恢复。
 */
@RestController
@RequestMapping("/api/admin/stress")
public class StressTestController {

    private final AuthService authService;
    private final SeckillService seckillService;
    private final ProductRepository productRepository;

    public StressTestController(AuthService authService, SeckillService seckillService,
                               ProductRepository productRepository) {
        this.authService = authService;
        this.seckillService = seckillService;
        this.productRepository = productRepository;
    }

    /**
     * 并发压力测试：模拟 N 个虚拟用户同时抢购同一商品。
     * 若商品不在秒杀时间窗口内，会临时调整为当前有效，测试结束后恢复原时间。
     */
    @PostMapping
    public ResponseEntity<?> stressTest(
            @RequestHeader(value = "Authorization", required = false) String auth,
            @RequestBody Map<String, Object> body) {

        if (!authService.isAdmin(ControllerUtil.parseBearerToken(auth))) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }

        Long productId = body.get("productId") instanceof Number ? ((Number) body.get("productId")).longValue() : null;
        int concurrency = body.get("concurrency") instanceof Number ? ((Number) body.get("concurrency")).intValue() : 50;
        if (productId == null) return ResponseEntity.badRequest().body(Map.of("error", "productId 不能为空"));
        if (concurrency < 1) concurrency = 10;
        if (concurrency > 10000) concurrency = 10000;

        Product product = productRepository.findById(productId).orElse(null);
        if (product == null) return ResponseEntity.badRequest().body(Map.of("error", "商品不存在"));

        Instant now = Instant.now();
        Instant origStart = product.getSeckillStartTime();
        Instant origEnd = product.getSeckillEndTime();
        boolean timeAdjusted = false;
        if (origStart != null && now.isBefore(origStart)) { timeAdjusted = true; }
        if (origEnd != null && now.isAfter(origEnd)) { timeAdjusted = true; }
        if (origStart == null && origEnd == null) { timeAdjusted = true; }
        if (timeAdjusted) {
            product.setSeckillStartTime(now.minus(1, ChronoUnit.MINUTES));
            product.setSeckillEndTime(now.plus(2, ChronoUnit.HOURS));
            productRepository.save(product);
        }

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);
        AtomicInteger repeatCount = new AtomicInteger(0);
        List<Map<String, Object>> details = Collections.synchronizedList(new ArrayList<>());

        int poolSize = Math.min(concurrency, 2000);
        ExecutorService pool = Executors.newFixedThreadPool(poolSize);
        CountDownLatch latch = new CountDownLatch(concurrency);
        CountDownLatch startGate = new CountDownLatch(1);

        long startMs = System.currentTimeMillis();

        for (int i = 0; i < concurrency; i++) {
            final long fakeUserId = 100000L + i;
            pool.submit(() -> {
                try { startGate.await(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
                long t0 = System.nanoTime();
                try {
                    SeckillService.SeckillResult result = seckillService.trySeckill(fakeUserId, productId, 1);
                    long costUs = (System.nanoTime() - t0) / 1000;
                    Map<String, Object> d = new LinkedHashMap<>();
                    d.put("userId", fakeUserId);
                    d.put("success", result.success);
                    d.put("message", result.message);
                    d.put("costUs", costUs);
                    details.add(d);
                    if (result.success) successCount.incrementAndGet();
                    else if (result.message != null && result.message.contains("已抢购")) repeatCount.incrementAndGet();
                    else failCount.incrementAndGet();
                } catch (Exception e) {
                    failCount.incrementAndGet();
                    Map<String, Object> d = new LinkedHashMap<>();
                    d.put("userId", fakeUserId);
                    d.put("success", false);
                    d.put("message", e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
                    d.put("costUs", (System.nanoTime() - t0) / 1000);
                    details.add(d);
                } finally {
                    latch.countDown();
                }
            });
        }
        startGate.countDown();

        try { latch.await(120, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
        pool.shutdown();
        try { pool.awaitTermination(30, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}

        if (timeAdjusted) {
            product.setSeckillStartTime(origStart);
            product.setSeckillEndTime(origEnd);
            productRepository.save(product);
        }

        long totalMs = System.currentTimeMillis() - startMs;
        int completed = details.size();
        long[] costs = details.stream().mapToLong(d -> ((Number) d.getOrDefault("costUs", 0L)).longValue()).toArray();
        Arrays.sort(costs);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("concurrency", concurrency);
        result.put("completedCount", completed);
        result.put("totalMs", totalMs);
        result.put("successCount", successCount.get());
        result.put("failCount", failCount.get());
        result.put("repeatCount", repeatCount.get());
        result.put("successRate", completed > 0 ? (successCount.get() * 100.0 / completed) : 0);
        result.put("qps", completed * 1000.0 / Math.max(totalMs, 1));
        if (costs.length > 0) {
            result.put("avgCostUs", Arrays.stream(costs).average().orElse(0));
            result.put("p50Us", costs[Math.min((int) (costs.length * 0.5), costs.length - 1)]);
            result.put("p95Us", costs[Math.min((int) (costs.length * 0.95), costs.length - 1)]);
            result.put("p99Us", costs[Math.min((int) (costs.length * 0.99), costs.length - 1)]);
            result.put("maxUs", costs[costs.length - 1]);
        } else {
            result.put("avgCostUs", 0);
            result.put("p50Us", 0);
            result.put("p95Us", 0);
            result.put("p99Us", 0);
            result.put("maxUs", 0);
        }
        result.put("details", details.subList(0, Math.min(details.size(), 30)));
        result.put("timeAdjusted", timeAdjusted);
        Map<String, Long> failReasons = details.stream()
                .filter(d -> !Boolean.TRUE.equals(d.get("success")))
                .map(d -> (String) d.get("message"))
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(m -> m, Collectors.counting()));
        result.put("failReasons", failReasons);
        if (completed < concurrency) {
            result.put("timeoutHint", "部分请求未在 120 秒内完成，可适当减少并发数");
        }
        return ResponseEntity.ok(result);
    }
}
