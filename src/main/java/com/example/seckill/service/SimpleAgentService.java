package com.example.seckill.service;

import com.example.seckill.entity.Product;
import com.example.seckill.entity.SeckillOrder;
import com.example.seckill.repository.ProductRepository;
import com.example.seckill.repository.SeckillOrderRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 极简AI Agent：意图识别 → 工具路由 → 执行 → 格式化回复
 */
@Service
public class SimpleAgentService {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private SeckillOrderRepository orderRepository;

    @Autowired
    private SeckillService seckillService;

    @Autowired
    private ConcurrencyEnhanceService enhanceService;

    @Autowired
    private AIChatService aiChatService;

    // 工具注册表
    private final Map<String, Tool> tools = new HashMap<>();

    // 意图→工具映射
    private final Map<String, String> intentToolMap = new HashMap<>();

    // 对话历史（短期记忆）
    private final Map<String, List<Map<String, Object>>> conversationMemory = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<Map<String, Object>>> eldest) {
            return size() > 200;
        }
    };

    public SimpleAgentService() {
        initTools();
        initIntentMapping();
    }

    /**
     * Agent主入口：接收用户消息，执行完整流程
     */
    public AgentResponse run(String message, Long userId) {
        String sessionId = String.valueOf(userId);

        // 1. 保存用户消息到记忆
        addToMemory(sessionId, "user", message);

        // 2. 意图识别
        String intent = recognizeIntent(message);

        // 3. 提取参数（商品关键词、数量等）
        Map<String, Object> params = extractParams(message, userId);

        // 4. 特殊意图处理
        AgentResponse response;
        switch (intent) {
            case "INTENT_COMPOUND":
                // 复合意图：先查库存再决定操作
                response = handleCompoundIntent(params, userId);
                break;
            case "INTENT_MULTI_STEPS":
                // 多步意图：序列执行
                response = handleMultiStepIntent(params, userId);
                break;
            default:
                // 单工具执行
                response = executeTool(intent, params, userId);
        }

        // 5. 保存AI回复到记忆
        addToMemory(sessionId, "agent", response.getReply());

        return response;
    }

    /**
     * 执行单个工具
     */
    private AgentResponse executeTool(String intent, Map<String, Object> params, Long userId) {
        String toolId = intentToolMap.get(intent);
        if (toolId == null) {
            // 无匹配工具，走原有AI回复
            String reply = aiChatService.getChatResponse((String) params.get("message"), String.valueOf(userId));
            return AgentResponse.text(reply);
        }

        Tool tool = tools.get(toolId);
        if (tool == null) {
            return AgentResponse.error("工具未找到: " + toolId);
        }

        // 执行工具
        ToolResult result = tool.execute(params, userId);

        // 格式化回复
        String reply = formatReply(result, intent, params);

        return new AgentResponse(reply, result.getData(), result.isSuccess(), intent);
    }

    /**
     * 处理复合意图（如："有货的话帮我买一个"）
     */
    private AgentResponse handleCompoundIntent(Map<String, Object> params, Long userId) {
        String productKeyword = (String) params.get("productKeyword");
        Long productId = findProductIdByKeyword(productKeyword);

        if (productId == null) {
            return AgentResponse.text("未找到相关商品，请确认商品名称。");
        }

        // Step1: 查库存
        int stock = queryRealStock(productId);

        if (stock <= 0) {
            // 无库存，询问是否加入候补
            String reply = "📦 " + getProductName(productId) + " 当前库存为0\n\n" +
                    "⚠️ 已售罄，您可以：\n" +
                    "1. 加入候补队列，有货时自动通知\n" +
                    "2. 查看其他推荐商品\n\n" +
                    "需要我帮您加入候补吗？";

            // 保存上下文，下次用户说"加入候补"可直接处理
            saveContext(userId, "pending_action", "join_waitlist");
            saveContext(userId, "pending_product_id", productId);

            return new AgentResponse(reply, Map.of("stock", 0, "productId", productId), true, "INTENT_COMPOUND_NO_STOCK");
        }

        // Step2: 有库存，执行下单
        int quantity = params.containsKey("quantity") ? (int) params.get("quantity") : 1;

        // 检查购买资格（是否已有票据）
        Map<String, Object> ticketStatus = enhanceService.getTicketStatus(productId, userId);
        if (ticketStatus.containsKey("hasTicket") && (Boolean) ticketStatus.get("hasTicket")) {
            // 有票据，使用票据购买
            String ticketId = (String) ticketStatus.get("ticketId");
            Map<String, Object> result = enhanceService.purchaseWithTicket(productId, userId, ticketId);

            String reply = result.get("success") != null && (Boolean) result.get("success")
                    ? "✅ 购买成功！\n📱 " + getProductName(productId) + "\n📦 使用票据下单完成，请到「我的订单」查看"
                    : "❌ 购买失败：" + result.get("message");

            return new AgentResponse(reply, result, (Boolean) result.get("success"), "INTENT_COMPOUND_BUY");
        }

        // 直接秒杀
        SeckillService.SeckillResult result = seckillService.trySeckill(userId, productId, quantity);

        String reply;
        if (result.success) {
            Long productPrice = getProductPrice(productId);
            reply = "✅ 购买成功！\n\n" +
                    "📱 " + getProductName(productId) + "\n" +
                    "💰 实付：¥" + String.format("%.2f", productPrice / 100.0) + "\n" +
                    "📦 库存剩余：" + (stock - quantity) + " 件\n\n" +
                    "订单已创建，请在「我的订单」中查看并支付。";
        } else {
            reply = "❌ 抢购失败：" + result.message + "\n\n" +
                    "💡 建议：\n" +
                    "• 刷新页面查看最新库存\n" +
                    "• 可加入候补队列等待补货\n" +
                    "• 多设备同时尝试提高成功率";
        }

        return new AgentResponse(reply, Map.of("result", result, "stock", stock), result.success, "INTENT_COMPOUND_BUY");
    }

    /**
     * 处理多步意图（序列执行多个工具）
     */
    private AgentResponse handleMultiStepIntent(Map<String, Object> params, Long userId) {
        // 示例：查询多个商品库存比较
        List<String> keywords = (List<String>) params.get("productKeywords");
        if (keywords == null || keywords.isEmpty()) {
            return AgentResponse.text("请指定要查询的商品");
        }

        StringBuilder reply = new StringBuilder("📊 商品库存对比\n\n");
        List<Map<String, Object>> results = new ArrayList<>();

        for (String keyword : keywords) {
            Long productId = findProductIdByKeyword(keyword);
            if (productId == null) {
                reply.append("❌ 未找到：").append(keyword).append("\n\n");
                continue;
            }

            int stock = queryRealStock(productId);
            Map<String, Object> priceInfo = enhanceService.getDynamicPrice(productId);

            String name = getProductName(productId);
            double price = priceInfo.containsKey("dynamicPrice")
                    ? ((Number) priceInfo.get("dynamicPrice")).doubleValue() / 100
                    : getProductPrice(productId) / 100.0;

            reply.append("📱 ").append(name).append("\n");
            reply.append("   💰 价格：¥").append(String.format("%.2f", price)).append("\n");
            reply.append("   📦 库存：").append(stock).append(" 件 ");
            reply.append(stock > 0 ? "✅有货" : "❌无货").append("\n\n");

            results.add(Map.of(
                    "productId", productId,
                    "name", name,
                    "stock", stock,
                    "price", price
            ));
        }

        reply.append("💡 输入「买XXX」可直接下单购买");

        return new AgentResponse(reply.toString(), Map.of("products", results), true, "INTENT_MULTI_STEPS");
    }

    // ==================== 工具定义 ====================

    private void initTools() {
        // 工具1: 查询库存
        tools.put("query_stock", new Tool("query_stock", "查询商品实时库存", (params, userId) -> {
            Long productId = (Long) params.get("productId");
            if (productId == null) {
                return ToolResult.fail("未指定商品");
            }
            int stock = queryRealStock(productId);
            return ToolResult.success(Map.of("stock", stock, "productId", productId));
        }));

        // 工具2: 查询价格
        tools.put("query_price", new Tool("query_price", "查询商品当前价格", (params, userId) -> {
            Long productId = (Long) params.get("productId");
            if (productId == null) {
                return ToolResult.fail("未指定商品");
            }
            Map<String, Object> priceInfo = enhanceService.getDynamicPrice(productId);
            return ToolResult.success(priceInfo);
        }));

        // 工具3: 立即购买
        tools.put("place_order", new Tool("place_order", "秒杀下单购买", (params, uid) -> {
            Long productId = (Long) params.get("productId");
            int quantity = params.containsKey("quantity") ? (int) params.get("quantity") : 1;

            SeckillService.SeckillResult result = seckillService.trySeckill(uid, productId, quantity);
            return result.success
                    ? ToolResult.success(Map.of("message", result.message != null ? result.message : "下单成功"))
                    : ToolResult.fail(result.message != null ? result.message : "下单失败");
        }));

        // 工具4: 加入候补
        tools.put("join_waitlist", new Tool("join_waitlist", "加入售罄候补队列", (params, uid) -> {
            Long productId = (Long) params.get("productId");
            Map<String, Object> result = enhanceService.joinWaitlist(productId, uid, 100);
            return result.get("success") != null && (Boolean) result.get("success")
                    ? ToolResult.success(result)
                    : ToolResult.fail((String) result.get("message"));
        }));

        // 工具5: 获取购买票据
        tools.put("get_ticket", new Tool("get_ticket", "获取排队购买资格票据", (params, uid) -> {
            Long productId = (Long) params.get("productId");
            int ttl = params.containsKey("ttlMinutes") ? (int) params.get("ttlMinutes") : 5;
            Map<String, Object> result = enhanceService.issuePurchaseTicket(productId, uid, ttl);
            return result.get("success") != null && (Boolean) result.get("success")
                    ? ToolResult.success(result)
                    : ToolResult.fail((String) result.get("message"));
        }));

        // 工具6: 查询我的订单
        tools.put("query_orders", new Tool("query_orders", "查询用户订单列表", (params, uid) -> {
            List<SeckillOrder> orders = orderRepository.findByUserIdOrderByCreatedAtDesc(uid);
            List<Map<String, Object>> simplified = new ArrayList<>();
            for (SeckillOrder o : orders) {
                Map<String, Object> orderMap = new HashMap<>();
                orderMap.put("orderId", o.getId());
                orderMap.put("productName", getProductName(o.getProductId()));
                orderMap.put("amount", o.getTotalAmount());
                simplified.add(orderMap);
            }
            return ToolResult.success(Map.of("orders", simplified, "count", simplified.size()));
        }));

        // 工具7: 智能推荐
        tools.put("recommend", new Tool("recommend", "智能推荐商品", (params, uid) -> {
            List<Map<String, Object>> recs = aiChatService.getSmartRecommendations(null);
            return ToolResult.success(Map.of("recommendations", recs));
        }));
    }

    private void initIntentMapping() {
        intentToolMap.put("INTENT_STOCK", "query_stock");
        intentToolMap.put("INTENT_PRICE", "query_price");
        intentToolMap.put("INTENT_BUY", "place_order");
        intentToolMap.put("INTENT_WAITLIST", "join_waitlist");
        intentToolMap.put("INTENT_TICKET", "get_ticket");
        intentToolMap.put("INTENT_ORDER", "query_orders");
        intentToolMap.put("INTENT_RECOMMEND", "recommend");
    }

    // ==================== 意图识别（增强版）====================

    private String recognizeIntent(String message) {
        String msg = message.toLowerCase();

        // 复合意图检测（查库存+下单）
        if (matchesAny(msg, "有货吗买", "有的话买", "有库存买", "有就下单", "有的话下单")) {
            return "INTENT_COMPOUND";
        }

        // 多商品比较意图
        if (matchesAny(msg, "和", "对比", "比较", "哪个") &&
                (matchesAny(msg, "库存") || matchesAny(msg, "价格"))) {
            return "INTENT_MULTI_STEPS";
        }

        // 加入候补
        if (matchesAny(msg, "候补", "排队", "等补货", "通知我")) {
            return "INTENT_WAITLIST";
        }

        // 获取票据
        if (matchesAny(msg, "票据", "资格", "购买资格")) {
            return "INTENT_TICKET";
        }

        // 立即购买
        if (matchesAny(msg, "买", "下单", "抢购", "我要", "入手", "拍")) {
            return "INTENT_BUY";
        }

        // 查订单
        if (matchesAny(msg, "订单", "买了什么", "我的订单", "购买记录")) {
            return "INTENT_ORDER";
        }

        // 推荐
        if (matchesAny(msg, "推荐", "什么好", "值得买", "热门")) {
            return "INTENT_RECOMMEND";
        }

        // 查库存（优先级低于购买）
        if (matchesAny(msg, "库存", "还有货", "剩多少", "有货", "卖完")) {
            return "INTENT_STOCK";
        }

        // 查价格
        if (matchesAny(msg, "价格", "多少钱", "现价", "折扣")) {
            return "INTENT_PRICE";
        }

        return "INTENT_GENERAL";
    }

    // ==================== 参数提取 ====================

    private Map<String, Object> extractParams(String message, Long userId) {
        Map<String, Object> params = new HashMap<>();
        params.put("message", message);
        params.put("userId", userId);

        // 提取商品关键词
        String productKeyword = extractProductKeyword(message);
        if (!productKeyword.isEmpty()) {
            params.put("productKeyword", productKeyword);
            Long productId = findProductIdByKeyword(productKeyword);
            if (productId != null) {
                params.put("productId", productId);
            }
        }

        // 提取数量
        int quantity = extractQuantity(message);
        if (quantity > 0) {
            params.put("quantity", quantity);
        }

        // 多商品关键词提取（用于对比）
        List<String> multiKeywords = extractMultipleKeywords(message);
        if (multiKeywords.size() > 1) {
            params.put("productKeywords", multiKeywords);
        }

        return params;
    }

    private String extractProductKeyword(String message) {
        String msg = message.toLowerCase();
        List<Product> allProducts = productRepository.findAll();

        // 1. 完整名称匹配
        for (Product p : allProducts) {
            if (msg.contains(p.getName().toLowerCase())) {
                return p.getName();
            }
        }

        // 2. 部分匹配
        for (Product p : allProducts) {
            String[] words = p.getName().split("[\\s\\-\\（\\(]");
            for (String word : words) {
                if (word.length() >= 2 && msg.contains(word.toLowerCase())) {
                    return word;
                }
            }
        }

        // 3. 品类关键词
        String[] categories = {"手机", "耳机", "电脑", "笔记本", "平板", "手表", "键盘", "鼠标",
                "电视", "冰箱", "空调", "洗衣机", "扫地机", "吸尘器", "音响", "相机"};
        for (String cat : categories) {
            if (msg.contains(cat)) return cat;
        }

        return "";
    }

    private List<String> extractMultipleKeywords(String message) {
        List<String> keywords = new ArrayList<>();
        String msg = message.toLowerCase();
        List<Product> allProducts = productRepository.findAll();

        for (Product p : allProducts) {
            String name = p.getName().toLowerCase();
            // 取商品名第一个核心词
            String keyword = name.split("[\\s\\-\\（\\(]")[0];
            if (msg.contains(keyword) && !keywords.contains(keyword)) {
                keywords.add(keyword);
            }
        }

        return keywords;
    }

    private int extractQuantity(String message) {
        // 匹配「买2个」「来3件」「5个」等
        String[] patterns = {"买(\\d+)", "来(\\d+)", "要(\\d+)", "订(\\d+)", "(\\d+)个", "(\\d+)件"};
        for (String pattern : patterns) {
            java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern);
            java.util.regex.Matcher m = p.matcher(message);
            if (m.find()) {
                return Integer.parseInt(m.group(1));
            }
        }
        return 1; // 默认1件
    }

    // ==================== 工具方法 ====================

    private Long findProductIdByKeyword(String keyword) {
        if (keyword == null || keyword.isEmpty()) return null;

        String lower = keyword.toLowerCase();
        List<Product> all = productRepository.findAll();

        // 精确匹配
        for (Product p : all) {
            if (p.getName().toLowerCase().contains(lower)) {
                return p.getId();
            }
        }

        // 模糊匹配
        for (Product p : all) {
            String[] words = p.getName().toLowerCase().split("[\\s\\-\\（\\(]");
            for (String word : words) {
                if (word.contains(lower) || lower.contains(word)) {
                    return p.getId();
                }
            }
        }

        return null;
    }

    private int queryRealStock(Long productId) {
        SeckillService.StockInfo info = seckillService.getStockInfo(productId);
        return info != null ? info.stock : 0;
    }

    private String getProductName(Long productId) {
        return productRepository.findById(productId)
                .map(Product::getName)
                .orElse("未知商品");
    }

    private Long getProductPrice(Long productId) {
        return productRepository.findById(productId)
                .map(p -> p.getSeckillPrice() != null ? p.getSeckillPrice() : 0L)
                .orElse(0L);
    }

    private void addToMemory(String sessionId, String role, String content) {
        List<Map<String, Object>> history = conversationMemory.computeIfAbsent(sessionId, k -> new ArrayList<>());
        history.add(Map.of("role", role, "content", content, "time", System.currentTimeMillis()));
        if (history.size() > 10) {
            conversationMemory.put(sessionId, new ArrayList<>(history.subList(history.size() - 10, history.size())));
        }
    }

    private void saveContext(Long userId, String key, Object value) {
        String sessionId = String.valueOf(userId);
        List<Map<String, Object>> history = conversationMemory.computeIfAbsent(sessionId, k -> new ArrayList<>());
        Map<String, Object> ctx = history.isEmpty() ? new HashMap<>() : new HashMap<>(history.get(history.size() - 1));
        ctx.put("_context_" + key, value);
    }

    private boolean matchesAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) return true;
        }
        return false;
    }

    private String formatReply(ToolResult result, String intent, Map<String, Object> params) {
        if (!result.isSuccess()) {
            return "❌ 操作失败：" + result.getError();
        }

        Map<String, Object> data = result.getData();

        switch (intent) {
            case "INTENT_STOCK":
                int stock = (int) data.getOrDefault("stock", 0);
                String name = params.containsKey("productKeyword") ? (String) params.get("productKeyword") : "该商品";
                if (stock <= 0) return "📦 " + name + "\n   库存：0 件\n   状态：❌ 已售罄\n\n建议加入候补队列，到货自动通知";
                if (stock <= 10) return "📦 " + name + "\n   库存：" + stock + " 件\n   状态：🔥 库存告急，建议立即抢购！";
                return "📦 " + name + "\n   库存：" + stock + " 件\n   状态：✅ 库存充足";

            case "INTENT_PRICE":
                Long price = ((Number) data.getOrDefault("dynamicPrice", 0)).longValue();
                Long original = ((Number) data.getOrDefault("originalPrice", 0)).longValue();
                int heat = (int) data.getOrDefault("heat", 0);
                String trend = (String) data.getOrDefault("trend", "stable");
                String trendEmoji = "hot".equals(trend) ? "🔥" : ("rising".equals(trend) ? "📈" : "📊");
                return "💰 当前价格：¥" + String.format("%.2f", price / 100.0) + "\n" +
                        "   原价：¥" + String.format("%.2f", original / 100.0) + "\n" +
                        "   热度：" + trendEmoji + " " + heat + "\n" +
                        "   趋势：" + ("hot".equals(trend) ? "极高，建议尽快下单" :
                        "rising".equals(trend) ? "上升中，价格可能上涨" : "平稳");

            case "INTENT_ORDER":
                int count = (int) data.getOrDefault("count", 0);
                return "📋 您共有 " + count + " 笔订单\n\n请到「我的订单」页面查看详情";

            case "INTENT_RECOMMEND":
                return "🎯 为您精选以下好物，可输入「买XXX」直接下单\n\n" +
                        "或询问「XXX还有货吗」查看实时库存";

            default:
                return result.getError() != null ? result.getError() : "操作完成";
        }
    }

    // ==================== 内部类 ====================

    @FunctionalInterface
    interface ToolExecutor {
        ToolResult execute(Map<String, Object> params, Long userId);
    }

    static class Tool {
        private final String id;
        private final String description;
        private final ToolExecutor executor;

        public Tool(String id, String description, ToolExecutor executor) {
            this.id = id;
            this.description = description;
            this.executor = executor;
        }

        public ToolResult execute(Map<String, Object> params, Long userId) {
            return executor.execute(params, userId);
        }
    }

    static class ToolResult {
        private final boolean success;
        private final Map<String, Object> data;
        private final String error;

        private ToolResult(boolean success, Map<String, Object> data, String error) {
            this.success = success;
            this.data = data;
            this.error = error;
        }

        public static ToolResult success(Map<String, Object> data) {
            return new ToolResult(true, data, null);
        }

        public static ToolResult fail(String error) {
            return new ToolResult(false, null, error);
        }

        public boolean isSuccess() { return success; }
        public Map<String, Object> getData() { return data; }
        public String getError() { return error; }
    }

    public static class AgentResponse {
        private final String reply;
        private final Map<String, Object> data;
        private final boolean success;
        private final String intent;

        public AgentResponse(String reply, Map<String, Object> data, boolean success, String intent) {
            this.reply = reply;
            this.data = data;
            this.success = success;
            this.intent = intent;
        }

        public static AgentResponse text(String text) {
            return new AgentResponse(text, null, true, "INTENT_TEXT");
        }

        public static AgentResponse error(String message) {
            return new AgentResponse(message, null, false, "INTENT_ERROR");
        }

        public String getReply() { return reply; }
        public Map<String, Object> getData() { return data; }
        public boolean isSuccess() { return success; }
        public String getIntent() { return intent; }
    }
}
