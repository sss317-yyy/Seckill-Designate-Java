package com.example.seckill.controller;

import com.example.seckill.service.AIChatService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ai")
public class AIChatController {

    @Autowired
    private AIChatService aiChatService;

    @PostMapping("/chat")
    public Map<String, Object> chat(@RequestBody Map<String, String> payload) {
        String message = payload.get("message");
        String userId = payload.getOrDefault("userId", "anonymous");

        String response = aiChatService.getChatResponse(message, userId);

        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("reply", response);
        return result;
    }

    @GetMapping("/recommend")
    public Map<String, Object> recommend(@RequestParam(defaultValue = "anonymous") String userId) {
        List<Map<String, Object>> recommendations = aiChatService.getSmartRecommendations(userId);
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("recommendations", recommendations);
        return result;
    }

    @GetMapping("/price-analysis/{productId}")
    public Map<String, Object> priceAnalysis(@PathVariable Long productId) {
        Map<String, Object> analysis = aiChatService.analyzePriceForProduct(productId);
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("analysis", analysis);
        return result;
    }

    @GetMapping("/difficulty")
    public Map<String, Object> difficulty() {
        List<Map<String, Object>> predictions = aiChatService.predictAllDifficulty();
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("predictions", predictions);
        return result;
    }

    @GetMapping("/price-guard/{productId}")
    public Map<String, Object> priceGuard(@PathVariable Long productId) {
        Map<String, Object> guard = aiChatService.priceGuard(productId);
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("guard", guard);
        return result;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return aiChatService.getAIStatus();
    }
}
