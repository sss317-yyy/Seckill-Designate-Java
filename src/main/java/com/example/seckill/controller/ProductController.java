package com.example.seckill.controller;

import com.example.seckill.entity.Product;
import com.example.seckill.service.AuthService;
import com.example.seckill.service.ProductService;
import com.example.seckill.service.SeckillMetricsService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 商品：用户端列表/详情（含已抢件数）；管理员端增删改、上下架、缓存刷新、预热。
 */
@RestController
@RequestMapping("/api")
public class ProductController {

    private final ProductService productService;
    private final AuthService authService;
    private final SeckillMetricsService metricsService;

    public ProductController(ProductService productService, AuthService authService,
                             SeckillMetricsService metricsService) {
        this.productService = productService;
        this.authService = authService;
        this.metricsService = metricsService;
    }

    /** 用户端：秒杀商品列表（含已抢件数 soldCount） */
    @GetMapping("/products")
    public ResponseEntity<List<Map<String, Object>>> list() {
        List<Map<String, Object>> list = productService.listOnSale().stream()
                .map(p -> productToMap(p, metricsService.getSoldCount(p.getId())))
                .collect(Collectors.toList());
        return ResponseEntity.ok(list);
    }

    /** 用户端：商品详情（含已抢件数），优先读缓存 */
    @GetMapping("/products/{id}")
    public ResponseEntity<?> detail(@PathVariable Long id) {
        return productService.getByIdWithCache(id)
                .map(p -> ResponseEntity.ok((Object) productToMap(p, metricsService.getSoldCount(p.getId()))))
                .orElse(ResponseEntity.notFound().build());
    }

    private static Map<String, Object> productToMap(Product p, long soldCount) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("name", p.getName());
        m.put("description", p.getDescription());
        m.put("imageUrl", p.getImageUrl());
        m.put("categoryId", p.getCategoryId());
        m.put("stock", p.getStock());
        m.put("status", p.getStatus());
        m.put("seckillPrice", p.getSeckillPrice());
        m.put("originalPrice", p.getOriginalPrice());
        m.put("seckillStartTime", p.getSeckillStartTime());
        m.put("seckillEndTime", p.getSeckillEndTime());
        m.put("createdAt", p.getCreatedAt());
        m.put("soldCount", soldCount);
        return m;
    }

    /** 管理员：新增/编辑秒杀商品（仅 ADMIN 角色） */
    @PostMapping("/admin/products")
    public ResponseEntity<?> saveProduct(@RequestHeader(value = "Authorization", required = false) String authorization,
                                         @RequestBody Product product) {
        String token = ControllerUtil.parseBearerToken(authorization);
        if (!authService.isAdmin(token)) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        Product saved = productService.save(product);
        return ResponseEntity.ok(saved);
    }

    /** 管理员：上下架、配置秒杀时间/库存/原价秒杀价（仅 ADMIN 角色） */
    @PutMapping("/admin/products/{id}")
    public ResponseEntity<?> updateProduct(@RequestHeader(value = "Authorization", required = false) String authorization,
                                            @PathVariable Long id, @RequestBody Product product) {
        String token = ControllerUtil.parseBearerToken(authorization);
        if (!authService.isAdmin(token)) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        product.setId(id);
        Product saved = productService.save(product);
        return ResponseEntity.ok(saved);
    }

    /** 管理员：缓存预热（仅 ADMIN 角色） */
    @PostMapping("/admin/products/{id}/warmup")
    public ResponseEntity<?> warmUp(@RequestHeader(value = "Authorization", required = false) String authorization,
                                    @PathVariable Long id) {
        String token = ControllerUtil.parseBearerToken(authorization);
        if (!authService.isAdmin(token)) {
            return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        }
        productService.warmUpProductCache(id);
        return ResponseEntity.ok(Map.of("message", "预热成功"));
    }
}
