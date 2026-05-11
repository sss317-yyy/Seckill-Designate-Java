package com.example.seckill.controller;

import com.example.seckill.service.MonitoringService;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/monitoring")
public class MonitoringController {

    private final MonitoringService monitoringService;

    public MonitoringController(MonitoringService monitoringService) {
        this.monitoringService = monitoringService;
    }

    @GetMapping("/metrics")
    public Map<String, Object> getCurrentMetrics() {
        return monitoringService.getCurrentMetrics();
    }

    @GetMapping("/qps-history")
    public Map<String, Object> getQPSHistory() {
        Map<String, Object> response = new HashMap<>();
        response.put("data", monitoringService.getQPSHistory());
        return response;
    }

    @GetMapping("/recent-seckill")
    public Map<String, Object> getRecentSeckill(@RequestParam(defaultValue = "10") int limit) {
        Map<String, Object> response = new HashMap<>();
        response.put("data", monitoringService.getRecentSeckillRecords(limit));
        return response;
    }

    @GetMapping("/health")
    public Map<String, Object> getSystemHealth() {
        return monitoringService.getSystemHealth();
    }

    @GetMapping("/dashboard")
    public Map<String, Object> getDashboardData() {
        Map<String, Object> dashboard = new HashMap<>();
        dashboard.put("metrics", monitoringService.getCurrentMetrics());
        dashboard.put("qpsHistory", monitoringService.getQPSHistory());
        dashboard.put("recentSeckill", monitoringService.getRecentSeckillRecords(10));
        dashboard.put("health", monitoringService.getSystemHealth());
        return dashboard;
    }

    @GetMapping("/test-data")
    public Map<String, Object> getTestData() {
        Map<String, Object> dashboard = new HashMap<>();
        
        Map<String, Object> metrics = new HashMap<>();
        metrics.put("currentQps", 150);
        metrics.put("onlineUsers", 38);
        metrics.put("totalRequests", 12543);
        metrics.put("totalSuccess", 11890);
        metrics.put("totalFail", 653);
        metrics.put("successRate", 94.79);
        metrics.put("timestamp", System.currentTimeMillis());
        
        List<Map<String, Object>> qpsHistory = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (int i = 9; i >= 0; i--) {
            Map<String, Object> point = new HashMap<>();
            point.put("time", now - i * 60000);
            point.put("qps", (int)(Math.random() * 200) + 50);
            qpsHistory.add(point);
        }
        
        List<Map<String, Object>> recentSeckill = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Map<String, Object> record = new HashMap<>();
            record.put("userId", String.valueOf(1001 + i));
            record.put("productId", String.valueOf(101 + i));
            record.put("amount", String.format("%.2f", 99.00 + i * 10));
            record.put("timestamp", String.valueOf(now - i * 5000));
            recentSeckill.add(record);
        }
        
        Map<String, Object> health = new HashMap<>();
        health.put("redis", "healthy");
        health.put("mysql", "healthy");
        health.put("rabbitmq", "healthy");
        
        dashboard.put("metrics", metrics);
        dashboard.put("qpsHistory", qpsHistory);
        dashboard.put("recentSeckill", recentSeckill);
        dashboard.put("health", health);
        
        return dashboard;
    }
}
