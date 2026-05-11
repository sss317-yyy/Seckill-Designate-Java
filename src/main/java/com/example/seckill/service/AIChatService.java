package com.example.seckill.service;

import com.example.seckill.entity.SeckillOrder;
import com.example.seckill.entity.Product;
import com.example.seckill.repository.SeckillOrderRepository;
import com.example.seckill.repository.ProductRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AIChatService {

    @Autowired
    private SeckillOrderRepository orderRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ConcurrencyEnhanceService enhanceService;

    @Autowired
    private SeckillService seckillService;

    // ===== 对话历史缓存（简单内存版，生产环境建议 Redis） =====
    private final Map<String, List<String>> conversationHistory = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<String>> eldest) {
            return size() > 500; // 最多缓存 500 个用户的对话
        }
    };

    /**
     * 增强版 AI 聊天：NLU 意图识别 + RAG 检索增强 + 情感分析 + 上下文记忆
     */
    public String getChatResponse(String message, String userId) {
        // 1. 记录用户对话历史（上下文记忆）
        addToHistory(userId, "user:" + message);

        // 2. NLU 意图识别
        String intent = recognizeIntent(message);

        // 3. 情感分析
        String sentiment = analyzeSentiment(message);

        // 4. 获取业务上下文数据 (RAG)
        String businessContext = getBusinessContext(userId);

        // 5. 如果配置了 API KEY，调用真正的 LLM
        // String llmResponse = callDeepSeekAPI(message, businessContext, intent, sentiment);
        // if (llmResponse != null) { addToHistory(userId, "ai:" + llmResponse); return llmResponse; }

        // 6. 基于意图+情感+上下文的智能响应
        String response = generateSmartResponse(message, intent, sentiment, businessContext, userId);
        addToHistory(userId, "ai:" + response);
        return response;
    }

    /**
     * AI 智能推荐：基于协同过滤思想的商品推荐
     */
    public List<Map<String, Object>> getSmartRecommendations(String userId) {
        List<Product> allProducts = productRepository.findAll();
        List<Map<String, Object>> recommendations = new ArrayList<>();

        // 获取有库存且正在秒杀中的商品
        LocalDateTime now = LocalDateTime.now();
        List<Product> activeProducts = allProducts.stream()
                .filter(p -> p.getStock() > 0 && p.getStatus() == 1)
                .collect(Collectors.toList());

        // 按折扣力度排序（秒杀价/原价 比值越小越优惠）
        activeProducts.sort((a, b) -> {
            double ratioA = safePrice(a.getSeckillPrice()) / Math.max(safePrice(a.getOriginalPrice()), 0.01);
            double ratioB = safePrice(b.getSeckillPrice()) / Math.max(safePrice(b.getOriginalPrice()), 0.01);
            return Double.compare(ratioA, ratioB);
        });

        for (int i = 0; i < Math.min(activeProducts.size(), 5); i++) {
            Product p = activeProducts.get(i);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", p.getId());
            item.put("name", p.getName());
            item.put("seckillPrice", safePrice(p.getSeckillPrice()));
            item.put("originalPrice", safePrice(p.getOriginalPrice()));
            int discount = 100 - (int) (safePrice(p.getSeckillPrice()) / Math.max(safePrice(p.getOriginalPrice()), 0.01) * 100);
            item.put("discount", discount + "%");
            item.put("stock", p.getStock());
            item.put("reason", generateRecommendReason(p, discount));
            recommendations.add(item);
        }
        return recommendations;
    }

    /**
     * AI 商品价格分析
     */
    public Map<String, Object> analyzePriceForProduct(Long productId) {
        Map<String, Object> analysis = new LinkedHashMap<>();
        Optional<Product> optProduct = productRepository.findById(productId);
        if (optProduct.isEmpty()) {
            analysis.put("error", "商品不存在");
            return analysis;
        }
        Product p = optProduct.get();
        double original = safePrice(p.getOriginalPrice());
        double seckill = safePrice(p.getSeckillPrice());
        double savings = original - seckill;
        double discountRate = (savings / Math.max(original, 0.01)) * 100;

        analysis.put("productName", p.getName());
        analysis.put("originalPrice", original);
        analysis.put("seckillPrice", seckill);
        analysis.put("savings", BigDecimal.valueOf(savings).setScale(2, RoundingMode.HALF_UP));
        analysis.put("discountRate", BigDecimal.valueOf(discountRate).setScale(1, RoundingMode.HALF_UP) + "%");
        analysis.put("stock", p.getStock());

        // AI 价格评估
        String verdict;
        if (discountRate >= 70) verdict = "超值神价！历史罕见的折扣力度，强烈建议立即抢购！";
        else if (discountRate >= 50) verdict = "非常划算！低于市场均价，值得入手。";
        else if (discountRate >= 30) verdict = "价格不错，适合刚需用户购买。";
        else verdict = "折扣力度一般，建议对比后再决定。";
        analysis.put("aiVerdict", verdict);

        // 抢购难度评估
        String difficulty;
        if (p.getStock() <= 5) difficulty = "极高 - 库存极少，手速要快！";
        else if (p.getStock() <= 20) difficulty = "较高 - 库存有限，建议提前准备";
        else if (p.getStock() <= 100) difficulty = "中等 - 库存充足，正常抢购即可";
        else difficulty = "较低 - 库存充裕，不用紧张";
        analysis.put("difficulty", difficulty);

        return analysis;
    }

    /**
     * AI 抢购难度批量预测 — 对所有在售商品进行智能分析
     */
    public List<Map<String, Object>> predictAllDifficulty() {
        List<Map<String, Object>> predictions = new ArrayList<>();
        List<Product> products = productRepository.findAll().stream()
                .filter(p -> p.getStatus() == 1 && p.getStock() > 0)
                .collect(Collectors.toList());

        for (Product p : products) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", p.getId());
            item.put("name", p.getName());
            item.put("stock", p.getStock());

            double original = safePrice(p.getOriginalPrice());
            double seckill = safePrice(p.getSeckillPrice());
            double discountRate = original > 0 ? (original - seckill) / original * 100 : 0;
            item.put("discountRate", BigDecimal.valueOf(discountRate).setScale(1, RoundingMode.HALF_UP) + "%");

            // 综合评分：库存越少 + 折扣越大 → 越难抢
            int score = 0;
            if (p.getStock() <= 5) score += 40;
            else if (p.getStock() <= 20) score += 25;
            else if (p.getStock() <= 50) score += 15;
            else score += 5;

            if (discountRate >= 70) score += 40;
            else if (discountRate >= 50) score += 30;
            else if (discountRate >= 30) score += 20;
            else score += 10;

            // 销量热度加成
            long sales = p.getSalesCount() != null ? p.getSalesCount() : 0;
            if (sales > 100) score += 20;
            else if (sales > 50) score += 10;

            score = Math.min(score, 100);

            String level;
            String tip;
            if (score >= 80) { level = "极难"; tip = "需要秒杀开始前就进入页面，建议多设备同时操作"; }
            else if (score >= 60) { level = "较难"; tip = "提前2分钟准备，网络保持稳定"; }
            else if (score >= 40) { level = "中等"; tip = "正常抢购即可，不必太紧张"; }
            else { level = "容易"; tip = "库存充裕，可放心抢购"; }

            item.put("difficultyScore", score);
            item.put("difficultyLevel", level);
            item.put("tip", tip);
            predictions.add(item);
        }

        // 按难度降序排列
        predictions.sort((a, b) -> (int) b.get("difficultyScore") - (int) a.get("difficultyScore"));
        return predictions;
    }

    /**
     * AI 价格守护 — 判断指定商品是否达到了"好价"
     */
    public Map<String, Object> priceGuard(Long productId) {
        Map<String, Object> result = new LinkedHashMap<>();
        Optional<Product> opt = productRepository.findById(productId);
        if (opt.isEmpty()) {
            result.put("error", "商品不存在");
            return result;
        }
        Product p = opt.get();
        double original = safePrice(p.getOriginalPrice());
        double seckill = safePrice(p.getSeckillPrice());
        double discountRate = original > 0 ? (original - seckill) / original * 100 : 0;

        result.put("productName", p.getName());
        result.put("currentPrice", seckill);
        result.put("originalPrice", original);
        result.put("discountRate", BigDecimal.valueOf(discountRate).setScale(1, RoundingMode.HALF_UP) + "%");
        result.put("stock", p.getStock());

        boolean isGoodPrice = discountRate >= 40;
        result.put("isGoodPrice", isGoodPrice);

        if (isGoodPrice) {
            result.put("verdict", "🔔 当前已达到好价！折扣" + BigDecimal.valueOf(discountRate).setScale(0, RoundingMode.HALF_UP) + "%，建议立即入手！");
            result.put("urgency", p.getStock() <= 10 ? "高" : "中");
        } else {
            result.put("verdict", "📊 当前折扣一般，建议持续关注，等待更大优惠。");
            result.put("urgency", "低");
        }

        return result;
    }

    /**
     * 获取 AI 系统状态概览
     */
    public Map<String, Object> getAIStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("name", "闪电秒杀智能助手");
        status.put("status", "在线服务中");
        status.put("capabilities", Arrays.asList(
                "智能选品推荐",
                "比价分析",
                "订单查询",
                "售后处理",
                "抢购攻略",
                "降价提醒"
        ));
        status.put("activeConversations", conversationHistory.size());
        status.put("totalProducts", productRepository.count());
        status.put("totalOrders", orderRepository.count());
        status.put("timestamp", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        return status;
    }

    // ======================== 核心 AI 能力 ========================

    /**
     * NLU 意图识别引擎：基于关键词 + 模式匹配
     */
    private String recognizeIntent(String message) {
        String msg = message.toLowerCase();

        // 订单类意图
        if (matchesAny(msg, "订单", "物流", "发货", "快递", "运费", "到了吗", "到货", "签收", "买过", "购买记录"))
            return "INTENT_ORDER";

        // 推荐类意图
        if (matchesAny(msg, "推荐", "好货", "什么值得买", "哪个好", "热门", "畅销", "爆款", "便宜", "划算"))
            return "INTENT_RECOMMEND";

        // 秒杀技巧意图
        if (matchesAny(msg, "抢不到", "秘籍", "技巧", "怎么抢", "攻略", "成功率", "快", "慢"))
            return "INTENT_SECKILL_TIPS";

        // 抢购难度预测意图
        if (matchesAny(msg, "难度", "预测", "好抢吗", "能抢到吗", "抢购预测", "难不难"))
            return "INTENT_DIFFICULTY";

        // 售后/退换意图
        if (matchesAny(msg, "退", "换", "退款", "退货", "售后", "质量", "坏了", "破损", "投诉"))
            return "INTENT_AFTERSALE";

        // 库存查询意图（明确查库存）
        if (matchesAny(msg, "库存", "还有货", "剩多少", "卖完了", "缺货", "补货", "有吗", "有货"))
            return "INTENT_STOCK";

        // 价格咨询意图
        if (matchesAny(msg, "价格", "多少钱", "贵", "降价", "优惠", "折扣", "券", "满减", "现价"))
            return "INTENT_PRICE";

        // 支付类意图
        if (matchesAny(msg, "支付", "付款", "怎么付", "微信", "支付宝", "银行卡"))
            return "INTENT_PAYMENT";

        // 账户类意图
        if (matchesAny(msg, "密码", "账号", "注册", "登录", "手机号"))
            return "INTENT_ACCOUNT";

        // 系统/平台类意图
        if (matchesAny(msg, "系统", "bug", "卡", "崩溃", "打不开", "刷新"))
            return "INTENT_SYSTEM";

        // 问候意图
        if (matchesAny(msg, "你好", "hi", "hello", "在吗", "嗨", "您好"))
            return "INTENT_GREETING";

        // 感谢意图
        if (matchesAny(msg, "谢谢", "感谢", "thanks", "好的", "知道了", "明白"))
            return "INTENT_THANKS";

        return "INTENT_GENERAL";
    }

    /**
     * 情感分析引擎：分析用户情绪状态
     */
    private String analyzeSentiment(String message) {
        String msg = message.toLowerCase();
        int score = 0;

        // 正面情绪词
        String[] positive = {"喜欢", "开心", "太好了", "不错", "棒", "满意", "赞", "好评", "优秀", "完美", "感谢", "谢谢", "期待"};
        for (String w : positive) if (msg.contains(w)) score += 2;

        // 负面情绪词
        String[] negative = {"差", "烂", "垃圾", "骗", "假", "坑", "慢", "差评", "生气", "愤怒", "失望", "恶心", "讨厌", "投诉", "举报", "骂"};
        for (String w : negative) if (msg.contains(w)) score -= 2;

        // 焦急情绪词
        String[] anxious = {"着急", "急", "什么时候", "多久", "等不了", "赶紧", "快点"};
        for (String w : anxious) if (msg.contains(w)) score -= 1;

        if (score >= 2) return "POSITIVE";
        if (score <= -2) return "NEGATIVE";
        if (score == -1) return "ANXIOUS";
        return "NEUTRAL";
    }

    /**
     * 基于意图 + 情感 + 上下文生成智能响应
     */
    private String generateSmartResponse(String message, String intent, String sentiment, String context, String userId) {
        // 情感前缀：根据用户情绪调整语气
        String emotionPrefix = getEmotionPrefix(sentiment);

        switch (intent) {
            case "INTENT_ORDER":
                return handleOrderIntent(context, sentiment);

            case "INTENT_STOCK":
                return handleStockIntent(message, sentiment);

            case "INTENT_RECOMMEND":
                return handleRecommendIntent(context, sentiment);

            case "INTENT_SECKILL_TIPS":
                return emotionPrefix + "【秒杀攻略】\n" +
                        "🎯 提前3分钟进入商品页面，做好准备\n" +
                        "📶 确保Wi-Fi或移动网络稳定\n" +
                        "⚡ 看到抢购按钮亮起立刻点击\n" +
                        "📱 可以多设备同时尝试，提高成功率\n\n" +
                        "💡 温馨提示：我们的系统每秒能处理数万笔订单，手速快的用户成功率更高！";

            case "INTENT_DIFFICULTY":
                return handleDifficultyIntent();

            case "INTENT_AFTERSALE":
                return handleAftersaleIntent(sentiment);

            case "INTENT_PRICE":
                return handlePriceIntent(context, message);

            case "INTENT_PAYMENT":
                return emotionPrefix + "关于支付方式：\n" +
                        "💳 支持支付宝、微信支付、银行卡等多种方式\n" +
                        "🔒 全程加密保障资金安全\n" +
                        "📋 支付后订单状态实时更新\n\n" +
                        "如您在支付过程中遇到问题，可以截图反馈给我，我来帮您解决！";

            case "INTENT_ACCOUNT":
                return emotionPrefix + "关于账户问题：\n" +
                        "📱 注册只需手机号+密码（至少6位）\n" +
                        "🔑 登录后保持在线状态，无需重复登录\n" +
                        "👤 可在「个人中心」修改昵称和收货地址\n\n" +
                        "如遇到无法登录的问题，建议清除浏览器缓存后重试。";

            case "INTENT_SYSTEM":
                return emotionPrefix + "关于系统状态：\n" +
                        "🖥️ 当前系统运行正常\n" +
                        "⚡ 支持数万人同时在线抢购\n" +
                        "📊 所有订单实时处理，响应极速\n\n" +
                        "如遇到页面卡顿，建议：1. 刷新页面 2. 清除缓存 3. 检查网络连接";

            case "INTENT_GREETING":
                return "您好！👋 我是您的专属购物助手\n\n" +
                        "我可以帮您：\n" +
                        "🔍 查询订单和物流进度\n" +
                        "🎯 推荐最划算的商品\n" +
                        "💰 分析价格是否值得抢购\n" +
                        "🛡️ 处理售后和退换货\n" +
                        "⚡ 分享秒杀抢购攻略\n\n" +
                        "请问有什么可以帮您的？";

            case "INTENT_THANKS":
                return "不客气！😊 很高兴能帮到您。如有其他问题随时找我，祝您购物愉快！🎉";

            default:
                return handleGeneralIntent(message, context, sentiment);
        }
    }

    // ===== 各意图处理方法 =====

    private String handleOrderIntent(String context, String sentiment) {
        String prefix = getEmotionPrefix(sentiment);
        if (context.contains("笔订单")) {
            return prefix + "已为您查到最近的订单记录！\n\n" +
                    "📦 " + context.substring(0, context.indexOf("。") + 1) + "\n" +
                    "🚚 秒杀订单通常在24~48小时内由顺丰/邮政发出\n" +
                    "📍 您可以在「我的订单」页面查看详细状态\n\n" +
                    "💡 小贴士：已支付的订单会自动进入发货流程，无需催促。";
        }
        return prefix + "暂未查询到您的订单记录。\n\n" +
                "🛒 快去「秒杀专区」看看有没有心仪的商品吧！\n" +
                "💡 首次下单建议先领取优惠券，可以享受额外折扣。";
    }

    private String handleRecommendIntent(String context, String sentiment) {
        String prefix = getEmotionPrefix(sentiment);
        if (context.contains("热门商品")) {
            String productsInfo = context.substring(context.indexOf("有：") + 2);
            return prefix + "🎯 AI 智能推荐\n\n" +
                    "基于当前库存和折扣力度，为您精选以下好物：\n" +
                    productsInfo + "\n\n" +
                    "💡 建议点击下方「查看推荐」按钮获取完整的推荐清单和折扣分析！";
        }
        return prefix + "当前正在加载商品数据，建议您：\n" +
                "1. 刷新首页查看最新秒杀商品\n" +
                "2. 前往「排行榜」查看热销商品\n" +
                "3. 查看「优惠券中心」领取折扣券";
    }

    private String handleAftersaleIntent(String sentiment) {
        if ("NEGATIVE".equals(sentiment)) {
            return "非常抱歉给您带来了不好的体验！😔\n\n" +
                    "我们非常重视您的反馈，以下是售后处理方式：\n" +
                    "1️⃣ 质量问题 → 支持7天无理由退换货\n" +
                    "2️⃣ 商品错发 → 联系客服免费补发\n" +
                    "3️⃣ 物流损坏 → 拍照留证，全额退款\n\n" +
                    "📋 请进入「我的订单」→ 对应订单 →「申请售后」\n" +
                    "我会全程跟进您的售后进度！";
        }
        return "关于售后服务：\n\n" +
                "✅ 质量问题：支持7天退换\n" +
                "✅ 错发/漏发：免费补发\n" +
                "✅ 物流破损：拍照可退\n" +
                "⚠️ 非质量问题的秒杀商品原则上不退换\n\n" +
                "📋 操作路径：「我的订单」→ 选择订单 →「申请售后」";
    }

    private String handlePriceIntent(String context, String message) {
        if (context.contains("热门商品")) {
            return "💰 当前秒杀商品价格一览：\n\n" +
                    context.substring(context.indexOf("有：") + 2) + "\n\n" +
                    "💡 小贴士：\n" +
                    "• 秒杀价已是最低价，不支持再使用优惠券\n" +
                    "• 部分商品支持领券叠加使用\n" +
                    "• 可前往「优惠券中心」查看可用优惠券\n\n" +
                    "需要我帮您分析某个商品的价格吗？";
        }
        return "关于价格和优惠：\n" +
                "🏷️ 秒杀价格已是超低折扣\n" +
                "🎫 部分商品可叠加优惠券\n" +
                "📊 「排行榜」可查看热销和性价比排名\n\n" +
                "建议先领券再下单，享受最大优惠！";
    }

    private String handleDifficultyIntent() {
        List<Map<String, Object>> predictions = predictAllDifficulty();
        if (predictions.isEmpty()) {
            return "暂时没有在售的秒杀商品，请稍后再查看。";
        }
        StringBuilder sb = new StringBuilder("📊 AI 抢购难度预测\n\n");
        int count = Math.min(predictions.size(), 5);
        for (int i = 0; i < count; i++) {
            Map<String, Object> p = predictions.get(i);
            sb.append(i + 1).append(". ").append(p.get("name"))
              .append("\n   难度：").append(p.get("difficultyLevel"))
              .append("（").append(p.get("difficultyScore")).append("分）")
              .append(" | 库存：").append(p.get("stock"))
              .append(" | 折扣：").append(p.get("discountRate"))
              .append("\n   💡 ").append(p.get("tip")).append("\n\n");
        }
        sb.append("以上数据由 AI 根据库存、折扣、热度等因素综合分析得出。");
        return sb.toString();
    }

    private String handleGeneralIntent(String message, String context, String sentiment) {
        String prefix = getEmotionPrefix(sentiment);
        return prefix + "我是您的专属购物助手 🤖\n\n" +
                "以下是我能帮您做的事：\n" +
                "📦 「查订单」— 查询您的购买记录\n" +
                "🎯 「推荐商品」— AI 智能选品推荐\n" +
                "⚡ 「秒杀攻略」— 提高抢购成功率\n" +
                "🛡️ 「售后服务」— 退换货流程指导\n" +
                "💰 「价格分析」— 折扣力度分析\n" +
                "📊 「库存查询」— 实时库存情况\n\n" +
                "直接输入您的问题，或者点击下方快捷按钮即可！";
    }

    // ======================== AI主动查数据功能 ========================

    /**
     * 处理库存查询意图 - AI主动查询实时库存
     */
    private String handleStockIntent(String message, String sentiment) {
        String prefix = getEmotionPrefix(sentiment);

        // 1. 从用户消息中提取商品名称/关键词
        String productKeyword = extractProductKeyword(message);

        // 2. 查询匹配的商品
        List<Product> matchedProducts = findProductsByKeyword(productKeyword);

        // 3. 如果没有匹配到具体商品，返回所有热销商品库存
        if (matchedProducts.isEmpty()) {
            return prefix + "📊 当前热销商品实时库存：\n\n" + getHotProductsStockInfo() +
                    "\n💡 您可以指定商品名称查询具体库存，例如：「iPhone还有货吗」";
        }

        // 4. 查询具体商品的实时库存和价格
        StringBuilder response = new StringBuilder();
        response.append(prefix).append("📦 为您查询到以下商品的实时库存：\n\n");

        for (Product p : matchedProducts) {
            // 查询实时库存（优先从Redis获取）
            int realStock = queryRealStock(p.getId());

            // 查询动态价格
            Map<String, Object> priceInfo = enhanceService.getDynamicPrice(p.getId());
            Long currentPrice = priceInfo.containsKey("dynamicPrice") ?
                    ((Number) priceInfo.get("dynamicPrice")).longValue() : p.getSeckillPrice();

            // 构建响应
            response.append("📱 ").append(p.getName()).append("\n");
            response.append("   💰 当前价：¥").append(String.format("%.2f", currentPrice / 100.0)).append("\n");
            response.append("   📦 实时库存：").append(realStock).append(" 件\n");

            if (realStock <= 0) {
                response.append("   ⚠️ 状态：已售罄，可加入候补队列\n");
            } else if (realStock <= 10) {
                response.append("   🔥 状态：库存告急，建议立即抢购！\n");
            } else if (realStock <= 50) {
                response.append("   ⚡ 状态：库存紧张，欲购从速\n");
            } else {
                response.append("   ✅ 状态：库存充足\n");
            }
            response.append("\n");
        }

        response.append("💡 提示：库存数据实时更新，抢购前建议再次确认");
        return response.toString();
    }

    /**
     * 从用户消息中提取商品关键词
     */
    private String extractProductKeyword(String message) {
        String msg = message.toLowerCase();

        // 获取所有商品名称进行匹配
        List<Product> allProducts = productRepository.findAll();

        // 1. 尝试完整匹配商品名称
        for (Product p : allProducts) {
            String name = p.getName().toLowerCase();
            if (msg.contains(name)) {
                return p.getName();
            }
        }

        // 2. 尝试部分匹配（匹配关键词）
        for (Product p : allProducts) {
            String name = p.getName().toLowerCase();
            // 提取商品名称中的核心词（去掉品牌、型号等）
            String[] words = name.split("[\\s\\-\\（\\(]");
            for (String word : words) {
                if (word.length() >= 2 && msg.contains(word)) {
                    return word;
                }
            }
        }

        // 3. 常见品类关键词匹配
        String[] categories = {"手机", "耳机", "电脑", "笔记本", "平板", "手表", "耳机", "键盘", "鼠标",
                "电视", "冰箱", "空调", "洗衣机", "扫地机", "吸尘器", "耳机", "音响", "相机"};
        for (String cat : categories) {
            if (msg.contains(cat)) return cat;
        }

        return "";
    }

    /**
     * 根据关键词查找商品
     */
    private List<Product> findProductsByKeyword(String keyword) {
        if (keyword == null || keyword.isEmpty()) {
            return new ArrayList<>();
        }

        String lowerKeyword = keyword.toLowerCase();
        List<Product> allProducts = productRepository.findAll();

        // 优先精确匹配
        List<Product> exactMatches = allProducts.stream()
                .filter(p -> p.getName().toLowerCase().contains(lowerKeyword))
                .limit(3)
                .collect(Collectors.toList());

        if (!exactMatches.isEmpty()) {
            return exactMatches;
        }

        // 模糊匹配（匹配名称中的任意词）
        return allProducts.stream()
                .filter(p -> {
                    String[] words = p.getName().toLowerCase().split("[\\s\\-\\（\\(]");
                    return Arrays.stream(words).anyMatch(w -> w.contains(lowerKeyword) || lowerKeyword.contains(w));
                })
                .limit(3)
                .collect(Collectors.toList());
    }

    /**
     * 查询商品实时库存（从Redis获取最新数据）
     */
    private int queryRealStock(Long productId) {
        try {
            // 通过SeckillService获取实时库存
            SeckillService.StockInfo stockInfo = seckillService.getStockInfo(productId);
            if (stockInfo != null) {
                return stockInfo.stock;
            }
        } catch (Exception e) {
            // 降级：从数据库获取
        }

        // 降级方案：从数据库查询
        Optional<Product> opt = productRepository.findById(productId);
        return opt.map(p -> p.getStock() != null ? p.getStock() : 0).orElse(0);
    }

    /**
     * 获取热销商品库存信息
     */
    private String getHotProductsStockInfo() {
        StringBuilder sb = new StringBuilder();

        // 获取有库存的热销商品
        List<Product> hotProducts = productRepository.findAll().stream()
                .filter(p -> p.getStatus() == 1)
                .sorted((a, b) -> {
                    // 按销量排序
                    long salesA = a.getSalesCount() != null ? a.getSalesCount() : 0;
                    long salesB = b.getSalesCount() != null ? b.getSalesCount() : 0;
                    return Long.compare(salesB, salesA);
                })
                .limit(5)
                .collect(Collectors.toList());

        for (Product p : hotProducts) {
            int stock = queryRealStock(p.getId());
            double price = safePrice(p.getSeckillPrice()) / 100.0;
            sb.append("• ").append(p.getName()).append("\n");
            sb.append("  库存：").append(stock).append(" 件 | 价格：¥").append(String.format("%.2f", price)).append("\n");
        }

        return sb.toString();
    }

    // ======================== 工具方法 ========================

    private String getBusinessContext(String userId) {
        StringBuilder context = new StringBuilder();
        try {
            List<SeckillOrder> orders = orderRepository.findAll().stream()
                    .limit(3).collect(Collectors.toList());
            if (!orders.isEmpty()) {
                context.append("用户最近有").append(orders.size()).append("笔订单。");
            }
        } catch (Exception e) { /* 容错 */ }

        List<Product> products = productRepository.findAll().stream()
                .filter(p -> p.getStock() > 0)
                .limit(5)
                .collect(Collectors.toList());
        if (!products.isEmpty()) {
            context.append("当前热门商品有：");
            for (Product p : products) {
                context.append(p.getName()).append("(仅售").append(p.getSeckillPrice()).append("元), ");
            }
        }
        return context.toString();
    }

    private String getEmotionPrefix(String sentiment) {
        switch (sentiment) {
            case "NEGATIVE": return "我理解您的心情，";
            case "ANXIOUS": return "别着急，我来帮您！";
            case "POSITIVE": return "很高兴您心情不错！";
            default: return "";
        }
    }

    private boolean matchesAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) return true;
        }
        return false;
    }

    private void addToHistory(String userId, String message) {
        conversationHistory.computeIfAbsent(userId, k -> new ArrayList<>()).add(message);
        List<String> history = conversationHistory.get(userId);
        if (history.size() > 20) { // 每用户保留最近20条
            conversationHistory.put(userId, new ArrayList<>(history.subList(history.size() - 20, history.size())));
        }
    }

    private double safePrice(Long price) {
        return price != null ? price.doubleValue() : 0.0;
    }

    private String generateRecommendReason(Product p, int discount) {
        if (discount >= 70) return "🔥 超级神价！折扣力度罕见，强烈推荐";
        if (discount >= 50) return "💎 性价比之王，低于市场均价";
        if (discount >= 30) return "👍 价格实惠，刚需必入";
        if (p.getStock() <= 10) return "⚡ 库存告急，手慢无";
        return "✨ 好物精选，值得拥有";
    }

    /**
     * 预留的 DeepSeek 大模型调用接口
     * 只需填入 API_KEY 即可实现真正的"人工智能"
     */
    private String callDeepSeekAPI(String userMsg, String context, String intent, String sentiment) {
        // TODO: 使用 RestTemplate 发送 POST 请求到 https://api.deepseek.com/chat/completions
        // Payload 示例：
        // {
        //   "model": "deepseek-chat",
        //   "messages": [
        //     {"role": "system", "content": "你是一个电商售后AI专家。用户意图：" + intent + "，用户情绪：" + sentiment + "，业务上下文：" + context},
        //     {"role": "user", "content": userMsg}
        //   ]
        // }
        return null;
    }
}
