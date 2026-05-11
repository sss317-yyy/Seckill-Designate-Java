package com.example.seckill.controller;

import com.example.seckill.entity.AuctionOrder;
import com.example.seckill.entity.AuctionProduct;
import com.example.seckill.service.AuthService;
import com.example.seckill.service.AuctionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 竞价：独立竞价商品、结束时间到自动结束、最高出价者付款。
 */
@RestController
@RequestMapping("/api/auction")
public class AuctionController {

    private final AuctionService auctionService;
    private final AuthService authService;

    public AuctionController(AuctionService auctionService, AuthService authService) {
        this.auctionService = auctionService;
        this.authService = authService;
    }

    // ==================== 管理员：竞价商品管理 ====================

    /** 上架竞价商品（名称、描述、起拍价-分、结束时间戳毫秒） */
    @PostMapping("/admin/products")
    public ResponseEntity<?> createProduct(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(authorization))) {
            return ResponseEntity.status(403).body(Map.of("success", false, "message", "需要管理员权限"));
        }
        String name = (String) body.get("name");
        String description = (String) body.get("description");
        Object startPriceObj = body.get("startPrice");
        Object endTimeObj = body.get("endTime");
        int startPrice = startPriceObj instanceof Number ? ((Number) startPriceObj).intValue() : 0;
        Instant endTime = null;
        if (endTimeObj instanceof Number) {
            endTime = Instant.ofEpochMilli(((Number) endTimeObj).longValue());
        }
        if (endTime == null && body.get("endTimeMinutes") instanceof Number) {
            int minutes = ((Number) body.get("endTimeMinutes")).intValue();
            endTime = Instant.now().plusSeconds(minutes * 60L);
        }
        Map<String, Object> result = auctionService.createAuctionProduct(
                name != null ? name.trim() : "竞价商品",
                description != null ? description.trim() : null,
                startPrice,
                endTime != null ? endTime : Instant.now().plusSeconds(3600));
        return ResponseEntity.ok(result);
    }

    /** 管理员：全部竞价商品列表 */
    @GetMapping("/admin/products")
    public ResponseEntity<?> adminList(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(authorization))) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        List<Map<String, Object>> list = auctionService.listAll().stream()
                .map(this::toProductDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(list);
    }

    /** 管理员：清空指定商品的竞价记录 */
    @DeleteMapping("/admin/products/{id}/records")
    public ResponseEntity<?> clearProductRecords(
            @PathVariable Long id,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(authorization))) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        auctionService.clearBidRecords(id);
        return ResponseEntity.ok(Map.of("success", true, "message", "已清空该商品的竞价记录"));
    }

    // ==================== 用户：进行中的竞价列表、状态、出价 ====================

    /** 进行中的竞价商品（未到结束时间） */
    @GetMapping("/products")
    public ResponseEntity<?> listActive() {
        List<Map<String, Object>> list = auctionService.listActive().stream()
                .map(this::toProductDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(list);
    }

    /** 单个竞价状态（含结束时间；若已到点会先关闭再返回） */
    @GetMapping("/products/{id}/status")
    public ResponseEntity<?> getStatus(@PathVariable Long id) {
        return ResponseEntity.ok(auctionService.getStatus(id));
    }

    /** 出价 */
    @PostMapping("/products/{id}/bid")
    public ResponseEntity<?> placeBid(
            @PathVariable Long id,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Object bidPriceObj = body != null ? body.get("bidPrice") : null;
        int bidPrice = bidPriceObj instanceof Number ? ((Number) bidPriceObj).intValue() : 0;
        if (bidPrice <= 0) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "出价必须大于0"));
        }
        String nickname = authService.getNicknameByUserId(userId);
        Map<String, Object> result = auctionService.placeBid(id, userId, nickname, bidPrice);
        return ResponseEntity.ok(result);
    }

    /** 我的竞价订单（待付款/已支付） */
    @GetMapping("/orders")
    public ResponseEntity<?> myAuctionOrders(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        List<Map<String, Object>> list = auctionService.findAuctionOrdersByUserId(userId).stream()
                .map(this::toOrderDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(list);
    }

    private Map<String, Object> toProductDto(AuctionProduct p) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", p.getId());
        m.put("name", p.getName());
        m.put("description", p.getDescription());
        m.put("startPrice", p.getStartPrice());
        m.put("endTime", p.getEndTime().toEpochMilli());
        m.put("status", p.getStatus());
        m.put("highestBidderId", p.getHighestBidderId());
        m.put("highestBidPrice", p.getHighestBidPrice());
        m.put("createdAt", p.getCreatedAt().toString());
        return m;
    }

    private Map<String, Object> toOrderDto(AuctionOrder o) {
        Map<String, Object> m = new HashMap<>();
        m.put("orderNo", o.getOrderNo());
        m.put("userId", o.getUserId());
        m.put("auctionProductId", o.getAuctionProductId());
        m.put("productName", o.getProductName());
        m.put("totalAmount", o.getTotalAmount());
        m.put("payStatus", o.getPayStatus());
        m.put("createdAt", o.getCreatedAt().toString());
        m.put("type", "AUCTION");
        return m;
    }
}
