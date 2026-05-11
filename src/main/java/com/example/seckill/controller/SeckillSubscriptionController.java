package com.example.seckill.controller;

import com.example.seckill.service.AuthService;
import com.example.seckill.service.SeckillSubscriptionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 秒杀提醒 / 订阅接口。
 */
@RestController
@RequestMapping("/api/seckill")
public class SeckillSubscriptionController {

    private final AuthService authService;
    private final SeckillSubscriptionService subscriptionService;

    public SeckillSubscriptionController(AuthService authService,
                                         SeckillSubscriptionService subscriptionService) {
        this.authService = authService;
        this.subscriptionService = subscriptionService;
    }

    /** 订阅某个商品的秒杀提醒 */
    @PostMapping("/subscribe/{productId}")
    public ResponseEntity<?> subscribe(@RequestHeader(value = "Authorization", required = false) String authorization,
                                       @PathVariable Long productId) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Map<String, Object> result = subscriptionService.subscribe(userId, productId);
        return ResponseEntity.ok(result);
    }

    /** 取消订阅 */
    @DeleteMapping("/subscribe/{productId}")
    public ResponseEntity<?> unsubscribe(@RequestHeader(value = "Authorization", required = false) String authorization,
                                         @PathVariable Long productId) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Map<String, Object> result = subscriptionService.unsubscribe(userId, productId);
        return ResponseEntity.ok(result);
    }

    /** 当前用户所有订阅记录 */
    @GetMapping("/subscriptions")
    public ResponseEntity<?> mySubscriptions(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        }
        List<Map<String, Object>> list = subscriptionService.listSubscriptions(userId);
        return ResponseEntity.ok(list);
    }

    /** 在给定分钟内即将开始、且当前用户已订阅的秒杀活动列表（用于轮询提醒）。 */
    @GetMapping("/reminders")
    public ResponseEntity<?> upcomingReminders(@RequestHeader(value = "Authorization", required = false) String authorization,
                                               @RequestParam(defaultValue = "30") int withinMinutes) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        }
        List<Map<String, Object>> list = subscriptionService.listUpcomingReminders(userId, withinMinutes);
        return ResponseEntity.ok(Map.of("items", list));
    }

    /** 查询当前用户对某商品是否已订阅，用于前端初始化按钮状态。 */
    @GetMapping("/subscribe/{productId}/status")
    public ResponseEntity<?> subscribeStatus(@RequestHeader(value = "Authorization", required = false) String authorization,
                                             @PathVariable Long productId) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        boolean subscribed = subscriptionService.isSubscribed(userId, productId);
        return ResponseEntity.ok(Map.of("subscribed", subscribed));
    }
}

