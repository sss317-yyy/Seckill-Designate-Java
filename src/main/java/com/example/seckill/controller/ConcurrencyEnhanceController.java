package com.example.seckill.controller;

import com.example.seckill.service.AuthService;
import com.example.seckill.service.ConcurrencyEnhanceService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 高并发增强功能控制器：排队票据、候补队列、动态定价、库存分批释放
 */
@RestController
@RequestMapping("/api/enhance")
public class ConcurrencyEnhanceController {

    private final ConcurrencyEnhanceService enhanceService;
    private final AuthService authService;

    public ConcurrencyEnhanceController(ConcurrencyEnhanceService enhanceService, AuthService authService) {
        this.enhanceService = enhanceService;
        this.authService = authService;
    }

    // ==================== 1. 排队资格票据化 ====================

    /**
     * 生成购买资格票据（管理员叫号后，用户可获取票据）
     */
    @PostMapping("/queue/{productId}/ticket/issue")
    public ResponseEntity<?> issueTicket(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) Map<String, Object> body) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        int ttlMinutes = body != null && body.get("ttlMinutes") != null ?
                ((Number) body.get("ttlMinutes")).intValue() : 5; // 默认5分钟
        return ResponseEntity.ok(enhanceService.issuePurchaseTicket(productId, userId, ttlMinutes));
    }

    /**
     * 使用票据购买
     */
    @PostMapping("/queue/{productId}/ticket/purchase")
    public ResponseEntity<?> purchaseWithTicket(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        String ticketId = body != null ? (String) body.get("ticketId") : null;
        if (ticketId == null || ticketId.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "票据ID不能为空"));
        }
        return ResponseEntity.ok(enhanceService.purchaseWithTicket(productId, userId, ticketId));
    }

    /**
     * 查询票据状态
     */
    @GetMapping("/queue/{productId}/ticket/status")
    public ResponseEntity<?> getTicketStatus(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        return ResponseEntity.ok(enhanceService.getTicketStatus(productId, userId));
    }

    // ==================== 2. 售罄候补机制 ====================

    /**
     * 加入候补队列
     */
    @PostMapping("/waitlist/{productId}/join")
    public ResponseEntity<?> joinWaitlist(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) Map<String, Object> body) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Integer maxWaitlist = body != null && body.get("maxWaitlist") != null ?
                ((Number) body.get("maxWaitlist")).intValue() : 100;
        return ResponseEntity.ok(enhanceService.joinWaitlist(productId, userId, maxWaitlist));
    }

    /**
     * 离开候补队列
     */
    @DeleteMapping("/waitlist/{productId}/leave")
    public ResponseEntity<?> leaveWaitlist(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        return ResponseEntity.ok(enhanceService.leaveWaitlist(productId, userId));
    }

    /**
     * 获取候补状态
     */
    @GetMapping("/waitlist/{productId}/status")
    public ResponseEntity<?> getWaitlistStatus(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        return ResponseEntity.ok(enhanceService.getWaitlistStatus(productId, userId));
    }

    /**
     * 处理候补队列（管理员手动触发）
     */
    @PostMapping("/waitlist/{productId}/process")
    public ResponseEntity<?> processWaitlist(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) Map<String, Object> body) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(authorization))) {
            return ResponseEntity.status(403).body(Map.of("success", false, "message", "需要管理员权限"));
        }
        int availableStock = body != null && body.get("availableStock") != null ?
                ((Number) body.get("availableStock")).intValue() : 10;
        return ResponseEntity.ok(enhanceService.processWaitlist(productId, availableStock));
    }

    // ==================== 3. AI 动态定价 ====================

    /**
     * 获取商品动态价格
     */
    @GetMapping("/price/{productId}/dynamic")
    public ResponseEntity<?> getDynamicPrice(@PathVariable Long productId) {
        return ResponseEntity.ok(enhanceService.getDynamicPrice(productId));
    }

    /**
     * 记录抢购热度（前端每次秒杀请求后调用）
     */
    @PostMapping("/price/{productId}/heat")
    public ResponseEntity<?> recordHeat(@PathVariable Long productId) {
        enhanceService.recordHeat(productId);
        return ResponseEntity.ok(Map.of("success", true));
    }

    /**
     * AI 智能调价（管理员）
     */
    @PostMapping("/price/{productId}/adjust")
    public ResponseEntity<?> aiAdjustPrice(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) Map<String, Object> body) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(authorization))) {
            return ResponseEntity.status(403).body(Map.of("success", false, "message", "需要管理员权限"));
        }
        Integer maxAdjustment = body != null && body.get("maxAdjustmentPercent") != null ?
                ((Number) body.get("maxAdjustmentPercent")).intValue() : 20;
        return ResponseEntity.ok(enhanceService.aiAdjustPrice(productId, maxAdjustment));
    }

    // ==================== 4. 库存分批脉冲释放 ====================

    /**
     * 配置库存分批释放（管理员）
     */
    @PostMapping("/stock/{productId}/batch-config")
    public ResponseEntity<?> configureBatchRelease(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(authorization))) {
            return ResponseEntity.status(403).body(Map.of("success", false, "message", "需要管理员权限"));
        }
        Integer totalStock = body != null && body.get("totalStock") != null ?
                ((Number) body.get("totalStock")).intValue() : null;
        Integer batchSize = body != null && body.get("batchSize") != null ?
                ((Number) body.get("batchSize")).intValue() : 10;
        Integer intervalSeconds = body != null && body.get("intervalSeconds") != null ?
                ((Number) body.get("intervalSeconds")).intValue() : 60;

        if (totalStock == null || totalStock <= 0) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "总库存必须大于0"));
        }
        return ResponseEntity.ok(enhanceService.configureBatchRelease(productId, totalStock, batchSize, intervalSeconds));
    }

    /**
     * 手动释放下一批库存（管理员）
     */
    @PostMapping("/stock/{productId}/batch-release")
    public ResponseEntity<?> releaseNextBatch(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(authorization))) {
            return ResponseEntity.status(403).body(Map.of("success", false, "message", "需要管理员权限"));
        }
        return ResponseEntity.ok(enhanceService.releaseNextBatch(productId));
    }

    /**
     * 获取分批释放状态
     */
    @GetMapping("/stock/{productId}/batch-status")
    public ResponseEntity<?> getBatchReleaseStatus(@PathVariable Long productId) {
        return ResponseEntity.ok(enhanceService.getBatchReleaseStatus(productId));
    }

    /**
     * 自动释放检查（定时任务端点，可由调度器调用）
     */
    @PostMapping("/stock/auto-release-check")
    public ResponseEntity<?> autoReleaseCheck(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        // 只允许管理员或内部调用
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(authorization))) {
            return ResponseEntity.status(403).body(Map.of("success", false, "message", "需要管理员权限"));
        }
        return ResponseEntity.ok(Map.of("success", true, "released", enhanceService.autoReleaseCheck()));
    }
}
