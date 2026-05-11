package com.example.seckill.controller;

import com.example.seckill.entity.Coupon;
import com.example.seckill.entity.UserCoupon;
import com.example.seckill.repository.CouponRepository;
import com.example.seckill.service.AuthService;
import com.example.seckill.service.CouponService;
import com.example.seckill.service.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
 
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 优惠券控制器
 */
@RestController
@RequestMapping("/api")
public class CouponController {

    private final CouponService couponService;
    private final CouponRepository couponRepository;
    private final AuthService authService;
    private final RateLimitService rateLimitService;

    public CouponController(CouponService couponService, CouponRepository couponRepository,
                            AuthService authService, RateLimitService rateLimitService) {
        this.couponService = couponService;
        this.couponRepository = couponRepository;
        this.authService = authService;
        this.rateLimitService = rateLimitService;
    }

    /** 获取可领取的优惠券列表 */
    @GetMapping("/coupons")
    public List<Map<String, Object>> getAvailableCoupons() {
        return couponService.getAvailableCoupons().stream()
                .map(this::couponToMap)
                .collect(Collectors.toList());
    }

    /** 领取优惠券 */
    @PostMapping("/coupons/{id}/claim")
    public ResponseEntity<?> claimCoupon(@PathVariable Long id,
                                          HttpServletRequest request,
                                          @RequestHeader(value = "Authorization", required = false) String auth) {
        Long userId = authService.getUserIdByToken(extractToken(auth)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }
        String clientIp = getClientIp(request);
        if (!rateLimitService.tryCouponClaim(userId, clientIp)) {
            return ResponseEntity.status(429).body(Map.of("success", false, "error", "请求过于频繁，请稍后再试"));
        }

        CouponService.ClaimResult result = couponService.claimCoupon(userId, id);
        if (result.success) {
            return ResponseEntity.ok(Map.of("success", true, "message", result.message));
        } else {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", result.message));
        }
    }

    /** 获取用户的优惠券 */
    @GetMapping("/user/coupons")
    public ResponseEntity<?> getUserCoupons(
            @RequestHeader(value = "Authorization", required = false) String auth,
            @RequestParam(required = false) String status) {
        Long userId = authService.getUserIdByToken(extractToken(auth)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }

        List<UserCoupon> userCoupons = couponService.getUserCoupons(userId, status);
        Set<Long> couponIds = userCoupons.stream().map(UserCoupon::getCouponId).collect(Collectors.toSet());
        Map<Long, Coupon> couponMap = couponIds.isEmpty()
                ? Collections.emptyMap()
                : couponRepository.findAllById(couponIds).stream().collect(Collectors.toMap(Coupon::getId, Function.identity()));
        List<Map<String, Object>> result = userCoupons.stream()
                .map(uc -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("id", uc.getId());
                    map.put("couponId", uc.getCouponId());
                    map.put("status", uc.getStatus());
                    map.put("claimedAt", uc.getClaimedAt());
                    map.put("usedAt", uc.getUsedAt());

                    Coupon c = couponMap.get(uc.getCouponId());
                    if (c != null) {
                        map.put("couponName", c.getName());
                        map.put("couponType", c.getType());
                        map.put("couponValue", c.getValue());
                        map.put("minAmount", c.getMinAmount());
                        map.put("endTime", c.getEndTime());
                    }

                    return map;
                })
                .collect(Collectors.toList());

        return ResponseEntity.ok(result);
    }

    /** 管理员：获取所有优惠券 */
    @GetMapping("/admin/coupons")
    public List<Coupon> getAllCoupons() {
        return couponService.getAllCoupons();
    }

    /** 管理员：创建优惠券 */
    @PostMapping("/admin/coupons")
    public ResponseEntity<?> createCoupon(@RequestBody Coupon coupon) {
        coupon.setId(null);
        coupon.setUsedCount(0);
        Coupon saved = couponService.saveCoupon(coupon);
        return ResponseEntity.ok(saved);
    }

    /** 管理员：更新优惠券 */
    @PutMapping("/admin/coupons/{id}")
    public ResponseEntity<?> updateCoupon(@PathVariable Long id, @RequestBody Coupon coupon) {
        return couponRepository.findById(id)
                .map(existing -> {
                    existing.setName(coupon.getName());
                    existing.setType(coupon.getType());
                    existing.setValue(coupon.getValue());
                    existing.setMinAmount(coupon.getMinAmount());
                    existing.setTotalCount(coupon.getTotalCount());
                    existing.setLimitPerUser(coupon.getLimitPerUser());
                    existing.setStartTime(coupon.getStartTime());
                    existing.setEndTime(coupon.getEndTime());
                    existing.setStatus(coupon.getStatus());
                    return ResponseEntity.ok(couponService.saveCoupon(existing));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    private Map<String, Object> couponToMap(Coupon c) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", c.getId());
        map.put("name", c.getName());
        map.put("type", c.getType());
        map.put("value", c.getValue());
        map.put("minAmount", c.getMinAmount());
        map.put("totalCount", c.getTotalCount());
        map.put("usedCount", c.getUsedCount());
        map.put("remaining", c.getTotalCount() - c.getUsedCount());
        map.put("limitPerUser", c.getLimitPerUser());
        map.put("startTime", c.getStartTime());
        map.put("endTime", c.getEndTime());
        return map;
    }

    private String extractToken(String auth) {
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7);
        }
        return null;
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
