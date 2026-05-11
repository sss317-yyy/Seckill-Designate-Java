package com.example.seckill.controller;

import com.example.seckill.service.RateLimitService;
import com.example.seckill.service.AuthService;
import com.example.seckill.service.SeckillMetricsService;
import com.example.seckill.service.SeckillService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/seckill")
public class SeckillController {

    private final AuthService authService;
    private final RateLimitService rateLimitService;
    private final SeckillService seckillService;
    private final SeckillMetricsService metricsService;

    public SeckillController(AuthService authService, RateLimitService rateLimitService, SeckillService seckillService,
                             SeckillMetricsService metricsService) {
        this.authService = authService;
        this.rateLimitService = rateLimitService;
        this.seckillService = seckillService;
        this.metricsService = metricsService;
    }

    @PostMapping("/do")
    public ResponseEntity<?> doSeckill(@RequestHeader(value = "Authorization", required = false) String authorization,
                                        HttpServletRequest request,
                                        @RequestBody Map<String, Object> body) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        String clientIp = getClientIp(request);
        if (!rateLimitService.trySeckill(userId, clientIp)) {
            return ResponseEntity.status(429).body(Map.of("success", false, "message", "请求过于频繁，请稍后再试"));
        }
        Object pid = body != null ? body.get("productId") : null;
        Object qty = body != null ? body.get("quantity") : null;
        Long productId = pid instanceof Number ? ((Number) pid).longValue() : null;
        Integer quantity = qty instanceof Number ? ((Number) qty).intValue() : 1;
        if (productId == null) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "商品ID不能为空"));
        }
        if (quantity == null || quantity < 1) quantity = 1;

        metricsService.recordSeckillRequest();
        SeckillService.SeckillResult result = seckillService.trySeckill(userId, productId, quantity);
        if (result.success) metricsService.recordSeckillSuccess();
        return ResponseEntity.ok(Map.of("success", result.success, "message", result.message));
    }

    private static String getClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String remote = request.getRemoteAddr();
        return remote != null ? remote : "unknown";
    }
}
