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
public class InventoryAdminController {

    private final InventoryService inventoryService;
    private final AuthService authService;

    public InventoryAdminController(InventoryService inventoryService, AuthService authService) {
        this.inventoryService = inventoryService;
        this.authService = authService;
    }

    private boolean isAdmin(String authorization) {
        String token = ControllerUtil.parseBearerToken(authorization);
        return authService.isAdmin(token);
    }

    /**
     * 获取某商品的库存预警配置。
     */
    @GetMapping("/{productId}")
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

    /**
     * 更新某商品的库存预警阈值和自动补货数量。
     */
    @PostMapping("/{productId}")
    public ResponseEntity<?> updateConfig(@RequestHeader(value = "Authorization", required = false) String authorization,
                                          @PathVariable Long productId,
                                          @RequestBody Map<String, Object> body) {
        if (!isAdmin(authorization)) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        Object low = body != null ? body.get("lowStockThreshold") : null;
        Object qty = body != null ? body.get("restockQuantity") : null;
        Integer lowVal = low instanceof Number ? ((Number) low).intValue() : null;
        Integer qtyVal = qty instanceof Number ? ((Number) qty).intValue() : null;
        inventoryService.configure(productId, lowVal, qtyVal);
        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "库存预警配置已更新"
        ));
    }
}

