package com.example.seckill.controller;

import com.example.seckill.service.AuthService;
import com.example.seckill.service.GroupBuyService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 拼团接口：创建团单、参团、查看我的拼团。
 */
@RestController
@RequestMapping("/api/group")
public class GroupBuyController {

    private final GroupBuyService groupBuyService;
    private final AuthService authService;

    public GroupBuyController(GroupBuyService groupBuyService, AuthService authService) {
        this.groupBuyService = groupBuyService;
        this.authService = authService;
    }

    /**
     * 用户发起拼团（成为团长）。
     */
    @PostMapping("/create")
    public ResponseEntity<?> create(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Object pid = body != null ? body.get("productId") : null;
        Object tsize = body != null ? body.get("targetSize") : null;
        Object expire = body != null ? body.get("expireMinutes") : null;
        Long productId = pid instanceof Number ? ((Number) pid).longValue() : null;
        Integer targetSize = tsize instanceof Number ? ((Number) tsize).intValue() : null;
        Integer expireMinutes = expire instanceof Number ? ((Number) expire).intValue() : null;
        Map<String, Object> result = groupBuyService.createGroup(userId, productId, targetSize, expireMinutes);
        return ResponseEntity.ok(result);
    }

    /**
     * 用户参团。
     */
    @PostMapping("/{groupId}/join")
    public ResponseEntity<?> join(
            @PathVariable Long groupId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Map<String, Object> result = groupBuyService.joinGroup(groupId, userId);
        return ResponseEntity.ok(result);
    }

    /**
     * 我参与/发起的拼团列表。
     */
    @GetMapping("/my")
    public ResponseEntity<?> myGroups(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        }
        return ResponseEntity.ok(groupBuyService.listMyGroups(userId));
    }

    /**
     * 管理员：手动触发过期拼团扫描。
     */
    @PostMapping("/admin/expire/scan")
    public ResponseEntity<?> scanExpired(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        String token = ControllerUtil.parseBearerToken(authorization);
        if (!authService.isAdmin(token)) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        int count = groupBuyService.markExpiredGroupsFailed();
        return ResponseEntity.ok(Map.of("success", true, "processed", count));
    }
}

