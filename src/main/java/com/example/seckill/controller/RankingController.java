package com.example.seckill.controller;

import com.example.seckill.service.AuthService;
import com.example.seckill.service.RankingService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 排行榜控制器
 */
@RestController
@RequestMapping("/api/ranking")
public class RankingController {

    private final RankingService rankingService;
    private final AuthService authService;

    public RankingController(RankingService rankingService, AuthService authService) {
        this.rankingService = rankingService;
        this.authService = authService;
    }

    /** 商品销量排行榜 */
    @GetMapping("/products")
    public List<Map<String, Object>> getProductSalesRank(
            @RequestParam(defaultValue = "10") int top) {
        return rankingService.getProductSalesRank(Math.min(top, 100));
    }

    /** 用户消费排行榜 */
    @GetMapping("/users/spend")
    public List<Map<String, Object>> getUserSpendRank(
            @RequestParam(defaultValue = "10") int top) {
        return rankingService.getUserSpendRank(Math.min(top, 100));
    }

    /** 秒杀达人排行榜 */
    @GetMapping("/users/seckill")
    public List<Map<String, Object>> getSeckillRank(
            @RequestParam(defaultValue = "10") int top) {
        return rankingService.getSeckillRank(Math.min(top, 100));
    }

    /** 获取当前用户的排名信息 */
    @GetMapping("/me")
    public ResponseEntity<?> getMyRankInfo(
            @RequestHeader(value = "Authorization", required = false) String auth) {
        Long userId = authService.getUserIdByToken(extractToken(auth)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }

        Map<String, Object> rankInfo = rankingService.getUserRankInfo(userId);
        return ResponseEntity.ok(rankInfo);
    }

    /** 获取所有排行榜汇总 */
    @GetMapping("/all")
    public Map<String, Object> getAllRankings(
            @RequestParam(defaultValue = "10") int top) {
        Map<String, Object> result = new HashMap<>();
        result.put("productSales", rankingService.getProductSalesRank(Math.min(top, 50)));
        result.put("userSpend", rankingService.getUserSpendRank(Math.min(top, 50)));
        result.put("seckillMaster", rankingService.getSeckillRank(Math.min(top, 50)));
        return result;
    }

    private String extractToken(String auth) {
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7);
        }
        return null;
    }
}
