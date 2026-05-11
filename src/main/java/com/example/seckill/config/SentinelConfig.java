package com.example.seckill.config;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;

/**
 * Sentinel 限流规则：
 * - 登录/注册：单 IP 1 分钟最多 5 次（在 Controller 中按 IP 资源名限流）
 * - 秒杀单用户：1 分钟最多 2 次
 * - 秒杀全局：QPS 1000
 */
@Configuration
public class SentinelConfig {

    @Value("${seckill.global-qps-limit:1000}")
    private int globalQpsLimit;

    @PostConstruct
    public void init() {
        List<FlowRule> rules = new ArrayList<>();
        // 秒杀全局 QPS 限制
        FlowRule global = new FlowRule();
        global.setResource("seckill_global");
        global.setGrade(RuleConstant.FLOW_GRADE_QPS);
        global.setCount(globalQpsLimit);
        rules.add(global);
        FlowRuleManager.loadRules(rules);
    }
}
