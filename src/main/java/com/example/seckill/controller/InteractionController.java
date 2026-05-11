package com.example.seckill.controller;

import com.example.seckill.service.AuthService;
import com.example.seckill.service.InteractionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 高并发互动控制器：点赞、评论/弹幕、库存进度
 */
@RestController
@RequestMapping("/api/interaction")
public class InteractionController {

    private final InteractionService interactionService;
    private final AuthService authService;

    public InteractionController(InteractionService interactionService, AuthService authService) {
        this.interactionService = interactionService;
        this.authService = authService;
    }

    // ==================== 点赞接口 ====================

    /**
     * 点赞商品
     */
    @PostMapping("/like/{productId}")
    public ResponseEntity<?> likeProduct(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Map<String, Object> result = interactionService.likeProduct(productId, userId);
        return ResponseEntity.ok(result);
    }

    /**
     * 取消点赞
     */
    @DeleteMapping("/like/{productId}")
    public ResponseEntity<?> unlikeProduct(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Map<String, Object> result = interactionService.unlikeProduct(productId, userId);
        return ResponseEntity.ok(result);
    }

    /**
     * 获取点赞状态
     */
    @GetMapping("/like/{productId}")
    public ResponseEntity<?> getLikeStatus(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        Map<String, Object> status = interactionService.getLikeStatus(productId, userId);
        return ResponseEntity.ok(status);
    }

    // ==================== 评论/弹幕接口 ====================

    /**
     * 发送评论/弹幕
     */
    @PostMapping("/comment/{productId}")
    public ResponseEntity<?> postComment(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        String content = body != null ? (String) body.get("content") : null;
        String nickname = body != null ? (String) body.get("nickname") : null;
        if (nickname == null || nickname.isEmpty()) {
            nickname = "用户" + userId;
        }
        Map<String, Object> result = interactionService.postComment(productId, userId, nickname, content);
        return ResponseEntity.ok(result);
    }

    /**
     * 获取评论列表
     */
    @GetMapping("/comments/{productId}")
    public ResponseEntity<?> getComments(
            @PathVariable Long productId,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "50") int limit) {
        List<Map<String, Object>> comments = interactionService.getComments(productId, offset, Math.min(limit, 100));
        long totalCount = interactionService.getCommentCount(productId);
        return ResponseEntity.ok(Map.of(
                "comments", comments,
                "totalCount", totalCount
        ));
    }

    /**
     * 获取最新评论（用于实时弹幕轮询）
     */
    @GetMapping("/comments/{productId}/latest")
    public ResponseEntity<?> getLatestComments(
            @PathVariable Long productId,
            @RequestParam(defaultValue = "0") long since) {
        List<Map<String, Object>> comments = interactionService.getLatestComments(productId, since);
        long totalCount = interactionService.getCommentCount(productId);
        return ResponseEntity.ok(Map.of(
                "comments", comments,
                "totalCount", totalCount,
                "timestamp", System.currentTimeMillis()
        ));
    }

    // ==================== 库存进度接口 ====================

    /**
     * 获取单个商品的库存进度
     */
    @GetMapping("/progress/{productId}")
    public ResponseEntity<?> getStockProgress(@PathVariable Long productId) {
        Map<String, Object> progress = interactionService.getStockProgress(productId);
        return ResponseEntity.ok(progress);
    }

    /**
     * 批量获取多个商品的库存进度
     */
    @PostMapping("/progress/batch")
    public ResponseEntity<?> getBatchStockProgress(@RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<Long> productIds = (List<Long>) body.get("productIds");
        if (productIds == null || productIds.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "productIds不能为空"));
        }
        List<Map<String, Object>> progressList = interactionService.getBatchStockProgress(productIds);
        return ResponseEntity.ok(progressList);
    }

    /**
     * 初始化商品初始库存（管理员）
     */
    @PostMapping("/progress/{productId}/init")
    public ResponseEntity<?> initStockProgress(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(authorization))) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        Integer initialStock = body != null ? (Integer) body.get("initialStock") : null;
        if (initialStock == null || initialStock <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "initialStock必须大于0"));
        }
        interactionService.initProductStock(productId, initialStock);
        return ResponseEntity.ok(Map.of("success", true, "message", "初始化成功"));
    }
}
