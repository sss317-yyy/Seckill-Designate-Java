package com.example.seckill.controller;

import com.example.seckill.service.AdvancedConcurrencyService;
import com.example.seckill.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 高级高并发场景控制器：抢红包、排队系统、预约抢购、实时竞价
 */
@RestController
@RequestMapping("/api/advanced")
public class AdvancedConcurrencyController {

    private final AdvancedConcurrencyService advancedService;
    private final AuthService authService;

    public AdvancedConcurrencyController(AdvancedConcurrencyService advancedService, AuthService authService) {
        this.advancedService = advancedService;
        this.authService = authService;
    }

    // ==================== 抢红包接口 ====================

    /**
     * 创建红包（管理员）
     */
    @PostMapping("/redpacket/create")
    public ResponseEntity<?> createRedPacket(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(authorization))) {
            return ResponseEntity.status(403).body(Map.of("success", false, "message", "需要管理员权限"));
        }
        Integer totalAmount = (Integer) body.get("totalAmount");
        Integer count = (Integer) body.get("count");
        if (totalAmount == null || count == null || totalAmount <= 0 || count <= 0) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "参数错误"));
        }
        Map<String, Object> result = advancedService.createRedPacket(totalAmount, count);
        return ResponseEntity.ok(result);
    }

    /**
     * 抢红包
     */
    @PostMapping("/redpacket/{packetId}/grab")
    public ResponseEntity<?> grabRedPacket(
            @PathVariable String packetId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        String nickname = authService.getNicknameByUserId(userId);
        Map<String, Object> result = advancedService.grabRedPacket(packetId, userId, nickname);
        return ResponseEntity.ok(result);
    }

    /**
     * 获取红包状态
     */
    @GetMapping("/redpacket/{packetId}/status")
    public ResponseEntity<?> getRedPacketStatus(@PathVariable String packetId) {
        Map<String, Object> status = advancedService.getRedPacketStatus(packetId);
        return ResponseEntity.ok(status);
    }

    /**
     * 获取活跃红包列表（有剩余的红包）
     */
    @GetMapping("/redpacket/active")
    public ResponseEntity<?> getActiveRedPackets() {
        Map<String, Object> result = advancedService.getActiveRedPackets();
        return ResponseEntity.ok(result);
    }

    // ==================== 排队系统接口 ====================

    /**
     * 加入排队
     */
    @PostMapping("/queue/{productId}/join")
    public ResponseEntity<?> joinQueue(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Map<String, Object> result = advancedService.joinQueue(productId, userId);
        return ResponseEntity.ok(result);
    }

    /**
     * 获取排队状态
     */
    @GetMapping("/queue/{productId}/status")
    public ResponseEntity<?> getQueueStatus(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        Map<String, Object> status = advancedService.getQueueStatus(productId, userId);
        return ResponseEntity.ok(status);
    }

    /**
     * 离开排队
     */
    @DeleteMapping("/queue/{productId}/leave")
    public ResponseEntity<?> leaveQueue(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Map<String, Object> result = advancedService.leaveQueue(productId, userId);
        return ResponseEntity.ok(result);
    }

    /**
     * 处理队列（管理员模拟叫号，放行 N 人进入「可购买」状态）
     */
    @PostMapping("/queue/{productId}/process")
    public ResponseEntity<?> processQueue(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) Map<String, Object> body) {
        if (!authService.isAdmin(ControllerUtil.parseBearerToken(authorization))) {
            return ResponseEntity.status(403).body(Map.of("success", false, "message", "需要管理员权限"));
        }
        int batchSize = 5;
        if (body != null && body.get("batchSize") != null) {
            batchSize = (Integer) body.get("batchSize");
        }
        Map<String, Object> result = advancedService.processQueue(productId, batchSize);
        return ResponseEntity.ok(result);
    }

    /**
     * 使用排队资格购买：轮到您后，可在此以秒杀价购买该商品 1 件。
     */
    @PostMapping("/queue/{productId}/purchase")
    public ResponseEntity<?> purchaseWithQueue(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Map<String, Object> result = advancedService.purchaseWithQueueQualification(productId, userId);
        return ResponseEntity.ok(result);
    }

    // ==================== 预约抢购接口 ====================

    /**
     * 预约商品
     */
    @PostMapping("/reservation/{productId}")
    public ResponseEntity<?> reserveProduct(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Map<String, Object> result = advancedService.reserveProduct(productId, userId);
        return ResponseEntity.ok(result);
    }

    /**
     * 取消预约
     */
    @DeleteMapping("/reservation/{productId}")
    public ResponseEntity<?> cancelReservation(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Map<String, Object> result = advancedService.cancelReservation(productId, userId);
        return ResponseEntity.ok(result);
    }

    /**
     * 获取预约状态
     */
    @GetMapping("/reservation/{productId}/status")
    public ResponseEntity<?> getReservationStatus(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        Map<String, Object> status = advancedService.getReservationStatus(productId, userId);
        return ResponseEntity.ok(status);
    }

    /**
     * 获取用户所有预约
     */
    @GetMapping("/reservation/my")
    public ResponseEntity<?> getMyReservations(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        List<Long> productIds = advancedService.getUserReservations(userId);
        return ResponseEntity.ok(Map.of("productIds", productIds));
    }

    // ==================== 实时竞价接口 ====================

    /**
     * 开始竞价（演示：任何人可选商品后开始，起拍价由前端根据商品秒杀价计算）
     */
    @PostMapping("/auction/{productId}/start")
    public ResponseEntity<?> startAuction(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body) {
        Object startPriceObj = body != null ? body.get("startPrice") : null;
        int startPrice = 0;
        if (startPriceObj instanceof Number) {
            startPrice = ((Number) startPriceObj).intValue();
        }
        if (startPrice <= 0) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "起拍价必须大于0（单位：分）"));
        }
        Map<String, Object> result = advancedService.startAuction(productId, startPrice);
        return ResponseEntity.ok(result);
    }

    /**
     * 出价
     */
    @PostMapping("/auction/{productId}/bid")
    public ResponseEntity<?> placeBid(
            @PathVariable Long productId,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        Integer bidPrice = (Integer) body.get("bidPrice");
        if (bidPrice == null || bidPrice <= 0) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "出价必须大于0"));
        }
        String nickname = authService.getNicknameByUserId(userId);
        Map<String, Object> result = advancedService.placeBid(productId, userId, nickname, bidPrice);
        return ResponseEntity.ok(result);
    }

    /**
     * 获取竞价状态
     */
    @GetMapping("/auction/{productId}/status")
    public ResponseEntity<?> getAuctionStatus(@PathVariable Long productId) {
        Map<String, Object> status = advancedService.getAuctionStatus(productId);
        return ResponseEntity.ok(status);
    }
}
