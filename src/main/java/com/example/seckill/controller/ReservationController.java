package com.example.seckill.controller;

import com.example.seckill.service.AuthService;
import com.example.seckill.service.ReservationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 秒杀预约/提醒接口。
 */
@RestController
@RequestMapping("/api/seckill/reserve")
public class ReservationController {

    private final ReservationService reservationService;
    private final AuthService authService;

    public ReservationController(ReservationService reservationService, AuthService authService) {
        this.reservationService = reservationService;
        this.authService = authService;
    }

    /**
     * 预约某个商品的秒杀。
     */
    @PostMapping("/{productId}")
    public ResponseEntity<?> reserve(@RequestHeader(value = "Authorization", required = false) String authorization,
                                     @PathVariable Long productId) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        return ResponseEntity.ok(reservationService.reserve(userId, productId));
    }

    /**
     * 取消预约。
     */
    @DeleteMapping("/{productId}")
    public ResponseEntity<?> cancel(@RequestHeader(value = "Authorization", required = false) String authorization,
                                    @PathVariable Long productId) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        return ResponseEntity.ok(reservationService.cancel(userId, productId));
    }

    /**
     * 查询当前用户对某个商品的预约状态与人数。
     */
    @GetMapping("/{productId}")
    public ResponseEntity<?> status(@RequestHeader(value = "Authorization", required = false) String authorization,
                                    @PathVariable Long productId) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        return ResponseEntity.ok(reservationService.getStatus(userId, productId));
    }

    /**
     * 当前用户的所有预约列表。
     */
    @GetMapping("/me")
    public ResponseEntity<?> myReservations(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }
        return ResponseEntity.ok(reservationService.listMyReservations(userId));
    }
}

