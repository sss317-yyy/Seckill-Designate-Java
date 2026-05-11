package com.example.seckill.controller;

import com.example.seckill.entity.AuctionOrder;
import com.example.seckill.entity.Product;
import com.example.seckill.entity.SeckillOrder;
import com.example.seckill.repository.ProductRepository;
import com.example.seckill.service.AuthService;
import com.example.seckill.service.AuctionService;
import com.example.seckill.service.OrderService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
public class OrderController {

    private final AuthService authService;
    private final OrderService orderService;
    private final AuctionService auctionService;
    private final ProductRepository productRepository;

    public OrderController(AuthService authService, OrderService orderService,
                           AuctionService auctionService, ProductRepository productRepository) {
        this.authService = authService;
        this.orderService = orderService;
        this.auctionService = auctionService;
        this.productRepository = productRepository;
    }

    /** 用户端：我的订单列表（秒杀 + 竞价合并，按时间排序） */
    @GetMapping("/orders")
    public ResponseEntity<?> myOrders(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        List<Map<String, Object>> seckill = orderService.findByUserId(userId).stream().map(this::toOrderDto).collect(Collectors.toList());
        List<Map<String, Object>> auction = auctionService.findAuctionOrdersByUserId(userId).stream()
                .map(o -> auctionOrderToDto(o)).collect(Collectors.toList());
        seckill.forEach(m -> m.put("type", "SECKILL"));
        auction.forEach(m -> m.put("type", "AUCTION"));
        seckill.addAll(auction);
        seckill.sort((a, b) -> ((String) b.get("createdAt")).compareTo((String) a.get("createdAt")));
        return ResponseEntity.ok(seckill);
    }

    /** 用户端：订单详情（支持秒杀与竞价订单） */
    @GetMapping("/orders/{orderNo}")
    public ResponseEntity<?> orderDetail(@RequestHeader(value = "Authorization", required = false) String authorization,
                                         @PathVariable String orderNo) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        var seckillOpt = orderService.findByOrderNoAndUserId(orderNo, userId);
        if (seckillOpt.isPresent()) return ResponseEntity.ok(toOrderDto(seckillOpt.get()));
        var auctionOpt = auctionService.findAuctionOrderByOrderNoAndUserId(orderNo, userId);
        if (auctionOpt.isPresent()) return ResponseEntity.ok(auctionOrderToDto(auctionOpt.get()));
        return ResponseEntity.notFound().build();
    }

    /** 管理员：订单列表，支持按支付状态筛选（仅 ADMIN 角色） */
    @GetMapping("/admin/orders")
    public ResponseEntity<?> adminOrders(@RequestHeader(value = "Authorization", required = false) String authorization,
                                         @RequestParam(required = false) String payStatus) {
        String token = ControllerUtil.parseBearerToken(authorization);
        if (!authService.isAdmin(token)) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        List<SeckillOrder> list = orderService.findAllByPayStatus(payStatus);
        return ResponseEntity.ok(list.stream().map(this::toOrderDto).collect(Collectors.toList()));
    }

    private Map<String, Object> toOrderDto(SeckillOrder o) {
        Product p = productRepository.findById(o.getProductId()).orElse(null);
        Map<String, Object> m = new HashMap<>();
        m.put("orderNo", o.getOrderNo());
        m.put("userId", o.getUserId());
        m.put("productId", o.getProductId());
        m.put("productName", p != null ? p.getName() : "");
        m.put("quantity", o.getQuantity());
        m.put("totalAmount", o.getTotalAmount());
        m.put("couponDiscount", o.getCouponDiscount() != null ? o.getCouponDiscount() : 0L);
        m.put("payAmount", o.getPayAmount());
        m.put("effectivePayAmount", o.getEffectivePayAmount());
        m.put("payStatus", o.getPayStatus());
        m.put("addressId", o.getAddressId());
        m.put("createdAt", o.getCreatedAt().toString());
        return m;
    }

    private Map<String, Object> auctionOrderToDto(AuctionOrder o) {
        Map<String, Object> m = new HashMap<>();
        m.put("orderNo", o.getOrderNo());
        m.put("userId", o.getUserId());
        m.put("auctionProductId", o.getAuctionProductId());
        m.put("productName", o.getProductName());
        m.put("quantity", 1);
        m.put("totalAmount", o.getTotalAmount());
        m.put("payStatus", o.getPayStatus());
        m.put("addressId", (Object) null);
        m.put("createdAt", o.getCreatedAt().toString());
        return m;
    }
}
