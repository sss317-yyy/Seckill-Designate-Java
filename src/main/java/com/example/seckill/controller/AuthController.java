package com.example.seckill.controller;

import com.example.seckill.dto.AuthResponse;
import com.example.seckill.dto.LoginRequest;
import com.example.seckill.dto.RegisterRequest;
import com.example.seckill.service.AuthService;
import com.example.seckill.service.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api")
public class AuthController {

    private final AuthService authService;
    private final RateLimitService rateLimitService;

    public AuthController(AuthService authService, RateLimitService rateLimitService) {
        this.authService = authService;
        this.rateLimitService = rateLimitService;
    }

    @GetMapping("/ping")
    public ResponseEntity<Map<String, String>> ping() {
        return ResponseEntity.ok(Map.of("status", "ok"));
    }

    /** 接口防刷：单 IP 1 分钟内最多 5 次（Sentinel/Redis 限流） */
    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody RegisterRequest req, HttpServletRequest request) {
        String ip = getClientIp(request);
        if (!rateLimitService.tryAuthByIp(ip)) {
            return ResponseEntity.status(429).body(Map.of("error", "请求过于频繁，请1分钟后再试"));
        }
        AuthResponse res = authService.register(req);
        return ResponseEntity.ok(res);
    }

    /** 管理员注册（需要管理员密钥 adminKey=seckill2026） */
    @PostMapping("/admin/register")
    public ResponseEntity<?> registerAdmin(@RequestBody Map<String, String> body, HttpServletRequest request) {
        String ip = getClientIp(request);
        if (!rateLimitService.tryAuthByIp(ip)) {
            return ResponseEntity.status(429).body(Map.of("error", "请求过于频繁，请1分钟后再试"));
        }
        String adminKey = body != null ? body.get("adminKey") : null;
        if (!"seckill2026".equals(adminKey)) {
            return ResponseEntity.status(403).body(Map.of("error", "管理员密钥错误"));
        }
        RegisterRequest req = new RegisterRequest();
        req.setPhone(body.get("phone"));
        req.setPassword(body.get("password"));
        req.setNickname(body.get("nickname"));
        AuthResponse res = authService.registerAdmin(req);
        return ResponseEntity.ok(res);
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest req, HttpServletRequest request) {
        String ip = getClientIp(request);
        if (!rateLimitService.tryAuthByIp(ip)) {
            return ResponseEntity.status(429).body(Map.of("error", "请求过于频繁，请1分钟后再试"));
        }
        AuthResponse res = authService.login(req);
        return ResponseEntity.ok(res);
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(@RequestHeader(value = "Authorization", required = false) String authorization) {
        String token = parseBearerToken(authorization);
        Optional<AuthResponse> opt = authService.me(token);
        if (opt.isPresent()) {
            return ResponseEntity.ok(opt.get());
        }
        return ResponseEntity.status(401).body(Map.of("error", "未登录"));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(@RequestHeader(value = "Authorization", required = false) String authorization) {
        String token = parseBearerToken(authorization);
        authService.logout(token);
        return ResponseEntity.ok(Map.of("message", "已退出"));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    private static String parseBearerToken(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        return authorization.substring(7).trim();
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
