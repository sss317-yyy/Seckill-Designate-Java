package com.example.seckill.controller;

import com.example.seckill.service.AuthService;
import com.example.seckill.service.SmartAgentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 智能AI Agent REST API 2.0
 */
@RestController
@RequestMapping("/api/agent")
public class SmartAgentController {

    @Autowired
    private SmartAgentService agentService;

    @Autowired
    private AuthService authService;

    /**
     * Agent主入口：智能对话，支持上下文
     */
    @PostMapping("/chat")
    public ResponseEntity<?> agentChat(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body) {

        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }

        String message = body != null && body.get("message") != null ? (String) body.get("message") : "";
        if (message.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "消息不能为空"));
        }

        // 调用新版智能Agent
        SmartAgentService.AgentResponse response = agentService.chat(message, userId);

        return ResponseEntity.ok(Map.of(
                "success", response.isSuccess(),
                "reply", response.getReply(),
                "intent", response.getIntent(),
                "data", response.getData(),
                "thinking", response.getThinking()
        ));
    }

    /**
     * 获取Agent能力说明
     */
    @GetMapping("/capabilities")
    public ResponseEntity<?> getCapabilities() {
        return ResponseEntity.ok(Map.of(
                "name", "闪电秒杀智能购物助手",
                "version", "2.0",
                "features", new String[]{
                        "🧠 上下文感知 - 支持多轮对话和指代理解",
                        "📦 智能查库存 - 实时库存+购买建议",
                        "💰 价格分析 - 当前价+折扣+热度分析",
                        "🛒 一句话下单 - 「买它」即可抢购",
                        "📋 订单查询 - 快速查看购买记录",
                        "🎯 智能推荐 - 个性化好物推荐",
                        "❓ 主动澄清 - 不确定时主动询问"
                },
                "examples", new String[]{
                        "iPhone还有货吗",
                        "扫地机器人多少钱",
                        "买它（需要先提到商品）",
                        "推荐商品",
                        "我的订单",
                        "候补（加入候补队列）"
                }
        ));
    }

    /**
     * 重置Agent会话（清除上下文）
     */
    @PostMapping("/reset")
    public ResponseEntity<?> resetSession(
            @RequestHeader(value = "Authorization", required = false) String authorization) {

        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "请先登录"));
        }

        agentService.resetSession(userId);
        return ResponseEntity.ok(Map.of("success", true, "message", "会话已重置"));
    }
}
