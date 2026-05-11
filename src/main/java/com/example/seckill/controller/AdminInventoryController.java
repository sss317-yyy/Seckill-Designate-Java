package com.example.seckill.controller;

import com.example.seckill.service.AuthService;
import com.example.seckill.service.InventoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 库存预警与自动补货配置（管理员）。
 */
@RestController
@RequestMapping("/api/admin/inventory")
public class AdminInventoryController {

    private final AuthService authService;
    private final InventoryService inventoryService;

    public AdminInventoryController(AuthService authService,
                                    InventoryService inventoryService) {
        this.authService = authService;
        this.inventoryService = inventoryService;
    }

    private boolean isAdmin(String authorization) {
        String token = ControllerUtil.parseBearerToken(authorization);
        return authService.isAdmin(token);
    }

    @PostMapping("/{productId}/config")
    public ResponseEntity<?> configure(@RequestHeader(value = "Authorization", required = false) String authorization,
                                       @PathVariable Long productId,
                                       @RequestBody Map<String, Object> body) {
        if (!isAdmin(authorization)) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        Integer low = body != null && body.get("lowStockThreshold") instanceof Number
                ? ((Number) body.get("lowStockThreshold")).intValue() : null;
        Integer qty = body != null && body.get("restockQuantity") instanceof Number
                ? ((Number) body.get("restockQuantity")).intValue() : null;
        if (low != null && low < 0) low = 0;
        if (qty != null && qty < 0) qty = 0;
        inventoryService.configure(productId, low, qty);
        return ResponseEntity.ok(Map.of("success", true));
    }

    @GetMapping("/{productId}/config")
    public ResponseEntity<?> getConfig(@RequestHeader(value = "Authorization", required = false) String authorization,
                                       @PathVariable Long productId) {
        if (!isAdmin(authorization)) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        InventoryService.InventoryConfig cfg = inventoryService.getConfig(productId);
        return ResponseEntity.ok(Map.of(
                "productId", cfg.productId,
                "lowStockThreshold", cfg.lowStockThreshold,
                "restockQuantity", cfg.restockQuantity
        ));
    }
}

