package com.example.seckill.service;

import com.example.seckill.entity.Coupon;
import com.example.seckill.entity.Product;
import com.example.seckill.entity.SeckillOrder;
import com.example.seckill.entity.UserCoupon;
import com.example.seckill.repository.ProductRepository;
import com.example.seckill.repository.SeckillOrderRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class SmartAgentService {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private SeckillOrderRepository orderRepository;

    @Autowired
    private SeckillService seckillService;

    @Autowired
    private ConcurrencyEnhanceService enhanceService;

    @Autowired
    private CouponService couponService;

    private final Map<String, UserSession> sessions = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, UserSession> eldest) {
            return size() > 500;
        }
    };

    private enum Intent { QUERY_STOCK, QUERY_PRICE, BUY_NOW, JOIN_WAITLIST, GET_TICKET, QUERY_ORDERS, QUERY_COUPONS, RECOMMEND, CLARIFY, GREETING, HELP }

    public AgentResponse chat(String message, Long userId) {
        UserSession session = getOrCreateSession(String.valueOf(userId));
        String normalized = normalizeMessage(message);
        List<String> thinking = new ArrayList<>();
        thinking.add("收到用户消息：「" + message + "」");

        Intent intent = recognizeIntent(normalized, session);
        thinking.add("意图识别结果：" + intentLabel(intent));

        ExtractedEntities entities = extractEntities(normalized, session, intent);
        Intent resolvedIntent = resolvePendingIntent(intent, normalized, entities, session);
        if (resolvedIntent != intent) {
            intent = resolvedIntent;
            thinking.add("结合上一轮追问，继续按「" + intentLabel(intent) + "」处理");
        }
        if (entities.productId != null) {
            thinking.add("识别到商品：「" + entities.productName + "」(ID:" + entities.productId + ")");
        }
        if (entities.quantity > 1) {
            thinking.add("识别到数量：" + entities.quantity + " 件");
        }

        if (requiresProduct(intent) && entities.productId == null) {
            thinking.add("该操作需要指定商品，但未识别到商品名，需要追问");
            return clarifyWithThinking(session, intent, "请先告诉我商品名，或直接说「买第1个」「看看第2个库存」。", thinking);
        }
        if (entities.productId != null) {
            session.contextProductId = entities.productId;
            session.contextProductName = entities.productName;
        }
        session.lastIntent = intent;
        session.lastUserMessage = message;
        AgentResponse response = execute(intent, entities, session, userId, thinking);
        if (!isFollowUpIntent(response.getIntent())) clearClarification(session);
        session.addHistory("user", message);
        session.addHistory("agent", response.getReply());
        return response;
    }

    public void resetSession(Long userId) {
        if (userId == null) return;
        synchronized (sessions) {
            sessions.remove(String.valueOf(userId));
        }
    }

    private AgentResponse execute(Intent intent, ExtractedEntities entities, UserSession session, Long userId, List<String> thinking) {
        return switch (intent) {
            case GREETING -> {
                thinking.add("用户打招呼，回复欢迎语并引导操作");
                yield new AgentResponse("您好！我是您的购物助手 😊\n\n我可以帮您：\n• 按预算和需求推荐商品\n• 查询商品库存和价格\n• 快速下单抢购\n• 查看订单和优惠券\n\n您想找什么类型的商品？可以直接告诉我，比如「推荐手机」或「3000以内的电脑」。", suggestions("推荐手机", "推荐电脑", "我的订单", "看看优惠券"), true, "GREETING", thinking);
            }
            case HELP -> {
                thinking.add("用户询问功能帮助，展示能力清单");
                yield new AgentResponse("我可以帮您做这些事：\n\n1️⃣ 推荐商品 — 告诉我预算和需求即可\n2️⃣ 查库存/价格 — 说出商品名就行\n3️⃣ 快速下单 — 说「买它」或「买第1个」\n4️⃣ 加入候补 — 没货时帮您排队\n5️⃣ 查订单 — 看您的购买记录\n\n试试说「3000以内推荐手机」或「iPhone有货吗」。", suggestions("3000以内推荐手机", "iPhone有货吗", "我的订单", "看看优惠券"), true, "HELP", thinking);
            }
            case QUERY_STOCK -> queryStock(entities.productId, thinking);
            case QUERY_PRICE -> queryPrice(entities.productId, userId, thinking);
            case BUY_NOW -> buyNow(userId, entities.productId, entities.quantity, thinking);
            case JOIN_WAITLIST -> joinWaitlist(userId, entities.productId, thinking);
            case GET_TICKET -> issueTicket(userId, entities.productId, thinking);
            case QUERY_ORDERS -> queryOrders(userId, thinking);
            case QUERY_COUPONS -> queryCoupons(userId, thinking);
            case RECOMMEND -> recommend(session.lastUserMessage, session, userId, thinking);
            case CLARIFY -> {
                thinking.add("无法明确识别意图，需要引导用户更清晰地表达需求");
                yield clarifyWithThinking(session, Intent.RECOMMEND, "不太确定您的意思呢 😅 您可以试试这样说：\n\n• 想找商品 → 「推荐手机」「3000以内的电脑」\n• 查某个商品 → 「iPhone有货吗」「扫地机器人多少钱」\n• 查订单 → 「我的订单」\n\n或者直接点下面的按钮试试？", thinking);
            }
        };
    }

    private Intent recognizeIntent(String message, UserSession session) {
        String lower = message.toLowerCase(Locale.ROOT);
        if (session.awaitingClarification && containsAny(lower, "是", "对", "可以", "好")) return session.pendingIntent != null ? session.pendingIntent : Intent.RECOMMEND;
        if (containsAny(lower, "优惠券", "优惠", "领券", "券")) return Intent.QUERY_COUPONS;
        if (containsAny(lower, "你好", "您好", "hello", "hi", "在吗")) return Intent.GREETING;
        if (containsAny(lower, "帮助", "怎么用", "功能")) return Intent.HELP;
        if (containsAny(lower, "订单", "我的订单", "购买记录")) return Intent.QUERY_ORDERS;
        if (containsAny(lower, "候补", "排队", "补货通知")) return Intent.JOIN_WAITLIST;
        if (containsAny(lower, "票据", "资格", "ticket", "token")) return Intent.GET_TICKET;
        if (containsAny(lower, "价格", "多少钱", "到手价", "折扣")) return Intent.QUERY_PRICE;
        if (containsAny(lower, "库存", "有货吗", "还有吗", "剩多少", "有没有货", "查库存", "看下库存")) return Intent.QUERY_STOCK;
        if (containsAny(lower, "买", "下单", "来一个", "抢购", "入手", "想买", "帮我买", "拿下")) return Intent.BUY_NOW;
        if (containsAny(lower, "推荐", "适合", "预算", "买什么", "怎么选", "选哪个", "送人", "办公用", "拍照好", "性价比", "看看别的", "别的", "其他", "换一个", "再推荐", "还有啥", "还有什么", "便宜点", "便宜一点", "划算点")) return Intent.RECOMMEND;
        return Intent.CLARIFY;
    }

    private ExtractedEntities extractEntities(String message, UserSession session, Intent intent) {
        ExtractedEntities entities = new ExtractedEntities();
        Integer index = extractRecommendationIndex(message);
        if (index != null && index >= 1 && index <= session.lastRecommendationProductIds.size()) {
            Long productId = session.lastRecommendationProductIds.get(index - 1);
            entities.productId = productId;
            entities.productName = getProductName(productId);
        } else if (requiresProduct(intent)) {
            ProductMatch match = findBestMatchingProduct(message);
            if (match != null) {
                entities.productId = match.productId;
                entities.productName = match.productName;
            } else if (session.contextProductId != null && containsAny(message, "这个", "它", "该商品")) {
                entities.productId = session.contextProductId;
                entities.productName = session.contextProductName;
            }
        } else if (session.contextProductId != null && containsAny(message, "这个", "它", "该商品")) {
            entities.productId = session.contextProductId;
            entities.productName = session.contextProductName;
        }
        entities.quantity = extractQuantity(message, intent);
        return entities;
    }

    private AgentResponse queryStock(Long productId, List<String> thinking) {
        thinking.add("用户想查询商品库存，定位商品ID: " + productId);
        String name = getProductName(productId);
        thinking.add("从数据库找到商品「" + name + "」");
        int stock = seckillService.getStockInfo(productId).stock;
        thinking.add("查询实时库存（Redis + DB）: " + stock + " 件");
        if (stock > 0) {
            thinking.add("库存充足，建议用户直接购买");
            return new AgentResponse("📦 「" + name + "」当前库存：" + stock + " 件。", suggestions("买它", name + "多少钱", "推荐类似商品", "我的订单"), true, "QUERY_STOCK", thinking);
        }
        thinking.add("库存为0，建议用户加入候补队列或看其他商品");
        return new AgentResponse("⚠️ 「" + name + "」当前库存不足。", suggestions("加入候补", "推荐类似商品", "看看别的", "我的订单"), true, "QUERY_STOCK", thinking);
    }

    private AgentResponse queryPrice(Long productId, Long userId, List<String> thinking) {
        thinking.add("用户询问商品价格，查询商品ID: " + productId);
        Product product = productRepository.findById(productId).orElse(null);
        if (product == null) return new AgentResponse("商品不存在。", suggestions("推荐商品", "我的订单"), false, "QUERY_PRICE");
        thinking.add("找到商品「" + product.getName() + "」");
        RecommendationContext context = buildContext(userId);
        long seckillPrice = product.getSeckillPrice() != null ? product.getSeckillPrice() : 0L;
        long originalPrice = product.getOriginalPrice() != null ? product.getOriginalPrice() : seckillPrice;
        int discount = originalPrice > 0 ? (int) ((originalPrice - seckillPrice) * 100 / Math.max(originalPrice, 1L)) : 0;
        thinking.add("原价 ¥" + String.format("%.2f", safePrice(originalPrice)) + " → 秒杀价 ¥" + String.format("%.2f", safePrice(seckillPrice)) + "，折扣力度 " + discount + "%");
        if (!context.couponSummaries.isEmpty()) {
            thinking.add("检查用户优惠券：发现可用券 " + context.couponSummaries.get(0) + "，叠加后更划算");
        } else {
            thinking.add("检查用户优惠券：当前无可用优惠券");
        }
        thinking.add(discount >= 20 ? "折扣力度较大，值得入手" : "折扣一般，可以对比其他商品");
        String extra = context.couponSummaries.isEmpty() ? "" : "\n可用优惠：" + context.couponSummaries.get(0);
        return new AgentResponse("💰 「" + product.getName() + "」秒杀价：¥" + String.format("%.2f", safePrice(seckillPrice)) + "，原价：¥" + String.format("%.2f", safePrice(originalPrice)) + "，约省" + discount + "%" + extra, suggestions("看看库存", "买它", "推荐类似商品", "我的订单"), true, "QUERY_PRICE", thinking);
    }

    private AgentResponse buyNow(Long userId, Long productId, Integer quantity, List<String> thinking) {
        int qty = quantity == null || quantity <= 0 ? 1 : quantity;
        String name = getProductName(productId);
        thinking.add("用户请求购买「" + name + "」× " + qty + " 件");
        thinking.add("发起秒杀下单请求，用户ID: " + userId + "，商品ID: " + productId);
        SeckillService.SeckillResult result = seckillService.trySeckill(userId, productId, qty);
        String message = result.message != null ? result.message : (result.success ? "下单成功" : "下单失败");
        if (result.success) {
            thinking.add("秒杀成功！订单已创建，库存已扣减");
            return new AgentResponse("🛒 " + message, suggestions("我的订单", "继续推荐", "看看优惠券"), true, "BUY_SUCCESS", thinking);
        }
        if (message.contains("库存不足")) {
            thinking.add("下单失败：库存不足，可建议加入候补");
            return new AgentResponse("⚠️ " + message, suggestions("加入候补", "推荐类似商品", "看看别的", "我的订单"), false, "BUY_NO_STOCK", thinking);
        }
        thinking.add("下单失败：" + message);
        return new AgentResponse("❌ " + message, suggestions("看看库存", "推荐商品", "我的订单"), false, "BUY_FAILED", thinking);
    }

    private AgentResponse joinWaitlist(Long userId, Long productId, List<String> thinking) {
        String name = getProductName(productId);
        thinking.add("用户请求加入「" + name + "」的候补队列");
        Map<String, Object> result = enhanceService.joinWaitlist(productId, userId, 100);
        boolean success = Boolean.TRUE.equals(result.get("success"));
        thinking.add(success ? "成功加入候补，当补货时会自动通知" : "加入候补失败：" + result.getOrDefault("message", "未知原因"));
        return new AgentResponse(String.valueOf(result.getOrDefault("message", success ? "加入候补成功" : "加入候补失败")), suggestions("看看库存", "推荐类似商品", "我的订单"), success, success ? "WAITLIST_SUCCESS" : "JOIN_WAITLIST", thinking);
    }

    private AgentResponse issueTicket(Long userId, Long productId, List<String> thinking) {
        String name = getProductName(productId);
        thinking.add("用户请求获取「" + name + "」的购买票据");
        Map<String, Object> result = enhanceService.issuePurchaseTicket(productId, userId, 5);
        boolean success = Boolean.TRUE.equals(result.get("success"));
        thinking.add(success ? "票据获取成功，5分钟内有效" : "票据获取失败：" + result.getOrDefault("message", "未知原因"));
        return new AgentResponse(String.valueOf(result.getOrDefault("message", success ? "票据获取成功" : "票据获取失败")), suggestions("买它", "看看库存", "我的订单"), success, success ? "TICKET_SUCCESS" : "GET_TICKET", thinking);
    }

    private AgentResponse queryOrders(Long userId, List<String> thinking) {
        thinking.add("用户查询订单，用户ID: " + userId);
        List<SeckillOrder> orders = orderRepository.findByUserIdOrderByCreatedAtDesc(userId);
        thinking.add("数据库查询结果：共 " + orders.size() + " 条订单记录");
        if (orders.isEmpty()) {
            thinking.add("暂无订单，建议引导用户浏览商品");
            return new AgentResponse("📦 您暂时还没有订单。", suggestions("推荐商品", "预算3000推荐手机", "看看优惠券"), true, "ORDERS_EMPTY", thinking);
        }
        Set<Long> productIds = orders.stream().map(SeckillOrder::getProductId).collect(Collectors.toSet());
        Map<Long, Product> productMap = productRepository.findAllById(productIds).stream().collect(Collectors.toMap(Product::getId, p -> p));
        long paidCount = orders.stream().filter(o -> "PAID".equals(o.getPayStatus())).count();
        long pendingCount = orders.stream().filter(o -> "PENDING".equals(o.getPayStatus())).count();
        thinking.add("订单状态分布：已支付 " + paidCount + " 单，待支付 " + pendingCount + " 单");
        thinking.add("展示最近 " + Math.min(5, orders.size()) + " 条订单给用户");
        StringBuilder reply = new StringBuilder("📋 您最近的订单：\n\n");
        for (int i = 0; i < Math.min(5, orders.size()); i++) {
            SeckillOrder order = orders.get(i);
            Product product = productMap.get(order.getProductId());
            reply.append(i + 1).append(". ").append(product != null ? product.getName() : "未知商品").append("\n   状态：").append(formatOrderStatus(order.getPayStatus())).append("\n   金额：¥").append(String.format("%.2f", safePrice(order.getEffectivePayAmount()))).append("\n\n");
        }
        return new AgentResponse(reply.toString(), suggestions("再推荐一些", "看看优惠券", "查库存"), true, "QUERY_ORDERS", thinking);
    }

    private AgentResponse queryCoupons(Long userId, List<String> thinking) {
        thinking.add("用户查询可用优惠券");
        RecommendationContext context = buildContext(userId);
        if (context.couponSummaries.isEmpty()) {
            thinking.add("当前没有可用优惠券");
            return new AgentResponse("🎫 您当前没有可用优惠券。\n\n您可以先看看商品，满足活动条件后也许能领到新的优惠券。", suggestions("推荐商品", "看看热门商品", "我的订单"), true, "QUERY_COUPONS", thinking);
        }
        thinking.add("共找到 " + context.couponSummaries.size() + " 张可用优惠券");
        StringBuilder reply = new StringBuilder("🎫 您当前可用的优惠券：\n\n");
        for (int i = 0; i < context.couponSummaries.size(); i++) {
            reply.append(i + 1).append(". ").append(context.couponSummaries.get(i)).append("\n");
        }
        reply.append("\n要不要我顺便给您推荐几款能更好用上这些券的商品？");
        return new AgentResponse(reply.toString(), suggestions("推荐能用券的商品", "继续推荐", "我的订单"), true, "QUERY_COUPONS", thinking);
    }

    private AgentResponse recommend(String message, UserSession session, Long userId, List<String> thinking) {
        thinking.add("进入推荐流程，开始深度分析...");
        updateProfile(message, session);
        RecommendationContext context = buildContext(userId);

        // 思考：用户画像分析
        if (session.preferredCategory != null) thinking.add("用户偏好品类：" + session.preferredCategory);
        if (session.budgetMax != null && session.budgetMax < 999999) thinking.add("用户预算上限：¥" + session.budgetMax);
        if (session.shoppingScenario != null) thinking.add("使用场景：" + session.shoppingScenario);
        if (!session.preferenceTags.isEmpty()) thinking.add("关注特性：" + String.join("、", session.preferenceTags));

        // 思考：历史订单分析
        if (!context.recentOrderNames.isEmpty()) {
            thinking.add("查询用户历史订单，发现最近购买过：" + String.join("、", context.recentOrderNames));
            if (context.historyCategoryHint != null) thinking.add("据此推断用户对「" + context.historyCategoryHint + "」类商品有偏好");
        } else {
            thinking.add("该用户暂无历史订单记录");
        }

        // 思考：优惠券分析
        if (!context.couponSummaries.isEmpty()) {
            thinking.add("检查用户优惠券：持有 " + context.couponSummaries.size() + " 张可用券 → " + context.couponSummaries.get(0));
            if (context.bestCouponMinAmount != null) thinking.add("最优券门槛 ¥" + String.format("%.0f", context.bestCouponMinAmount / 100.0) + "，推荐时优先匹配能用券的商品");
        } else {
            thinking.add("用户当前无可用优惠券");
        }

        if ((session.preferredCategory == null || session.preferredCategory.isBlank()) && context.historyCategoryHint != null) session.preferredCategory = context.historyCategoryHint;
        if (session.preferredCategory == null || session.preferredCategory.isBlank()) {
            thinking.add("品类信息缺失，需要追问用户");
            beginFollowUp(session, Intent.RECOMMEND);
            String intro = "好的，我来帮您挑！" + (context.couponSummaries.isEmpty() ? "" : "\n💡 顺便说一下，您有可用优惠券：" + context.couponSummaries.get(0)) + "\n\n请问您想看哪类商品？\n• 手机/数码\n• 电脑/办公\n• 家居/家电\n\n直接告诉我就行，比如「推荐手机」或「3000以内的电脑」。";
            return new AgentResponse(intro, suggestions("推荐手机", "推荐电脑", "推荐家居", "看看优惠券"), true, "RECOMMEND_GUIDE", thinking);
        }
        if (session.budgetMax == null && requiresBudget(session.preferredCategory)) {
            thinking.add("品类已明确为「" + session.preferredCategory + "」，但预算未知，该品类价差大需要追问");
            beginFollowUp(session, Intent.RECOMMEND);
            return new AgentResponse("好的，您想看【" + session.preferredCategory + "】类商品 👌\n\n您的预算大概多少？这样我推荐得更准。\n比如直接说「3000以内」或「预算5000」。\n\n也可以告诉我用途，比如「拍照用」「办公用」「打游戏」。", suggestions("2000以内", "3000以内", "5000以内", "不限预算"), true, "RECOMMEND_GUIDE", thinking);
        }

        // 思考：执行商品筛选
        thinking.add("开始从商品库筛选...");
        List<Map<String, Object>> recs = buildRecommendationsWithThinking(session, context, thinking);

        if (recs.isEmpty()) {
            thinking.add("筛选结果为空，当前条件过于严格");
            return new AgentResponse("抱歉，按当前条件没找到合适的商品 😔\n\n您可以试试：\n• 提高一点预算\n• 换一个品类\n• 去掉某个限制条件\n\n或者直接告诉我新的需求？", suggestions("提高预算", "推荐别的品类", "不限预算", "看看热门商品"), false, "RECOMMEND_EMPTY", thinking);
        }

        thinking.add("最终选出 " + recs.size() + " 件最匹配的商品，按综合评分排序输出");

        session.lastRecommendationProductIds = recs.stream().map(item -> ((Number) item.get("id")).longValue()).collect(Collectors.toList());
        StringBuilder reply = new StringBuilder("🎯 我按您的需求筛了下：" + profileSummary(session) + "\n\n");
        if (!context.recentOrderNames.isEmpty()) reply.append("🧠 结合您最近的订单偏好：").append(String.join("、", context.recentOrderNames)).append("\n\n");
        for (int i = 0; i < recs.size(); i++) {
            Map<String, Object> item = recs.get(i);
            reply.append(i + 1).append(". ").append(item.get("name")).append("\n   💰 ¥").append(String.format("%.2f", ((Number) item.get("seckillPrice")).doubleValue())).append(" (省").append(item.get("discount")).append(")\n   📦 库存：").append(item.get("stock")).append(" 件\n   💡 ").append(item.get("reason")).append("\n\n");
        }
        if (!context.couponSummaries.isEmpty()) reply.append("🎫 可用优惠：").append(context.couponSummaries.get(0)).append("\n\n");
        reply.append("您可以继续说「买第1个」「看看第2个库存」或「再便宜一点的」。");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("recommendations", recs);
        data.put("couponTips", context.couponSummaries);
        data.put("suggestions", List.of("买第1个", "看看第1个库存", "性价比高一点", "拍照好一点"));
        return new AgentResponse(reply.toString(), data, true, "RECOMMEND", thinking);
    }

    private List<Map<String, Object>> buildRecommendationsWithThinking(UserSession session, RecommendationContext context, List<String> thinking) {
        List<Product> allProducts = productRepository.findAll();
        thinking.add("商品库共 " + allProducts.size() + " 件商品");
        List<Product> products = allProducts.stream().filter(p -> p.getStatus() != null && p.getStatus() == 1).filter(p -> p.getStock() != null && p.getStock() > 0).collect(Collectors.toList());
        thinking.add("筛选上架且有库存的商品：" + products.size() + " 件");
        if (session.preferredCategory != null && session.preferredCategory.contains("数码")) {
            products = products.stream().filter(p -> containsAny((p.getName() + " " + Objects.toString(p.getDescription(), "")).toLowerCase(Locale.ROOT), "手机", "数码", "耳机", "相机", "iphone", "华为", "小米", "荣耀", "oppo", "vivo")).collect(Collectors.toList());
            thinking.add("按品类「手机数码」过滤后剩余 " + products.size() + " 件");
        }
        if (session.preferredCategory != null && session.preferredCategory.contains("电脑")) {
            products = products.stream().filter(p -> containsAny((p.getName() + " " + Objects.toString(p.getDescription(), "")).toLowerCase(Locale.ROOT), "电脑", "笔记本", "办公", "平板", "显示器", "键盘", "鼠标", "macbook", "游戏本", "轻薄本")).collect(Collectors.toList());
            thinking.add("按品类「电脑办公」过滤后剩余 " + products.size() + " 件");
        }
        if (session.preferredCategory != null && session.preferredCategory.contains("家居")) {
            products = products.stream().filter(p -> containsAny((p.getName() + " " + Objects.toString(p.getDescription(), "")).toLowerCase(Locale.ROOT), "家居", "家电", "扫地", "空调", "净化", "门锁")).collect(Collectors.toList());
            thinking.add("按品类「智能家居」过滤后剩余 " + products.size() + " 件");
        }
        if (session.budgetMax != null && session.budgetMax < 999999) {
            long budgetFen = session.budgetMax * 100L;
            products = products.stream().filter(p -> (p.getSeckillPrice() != null ? p.getSeckillPrice() : 0L) <= budgetFen).collect(Collectors.toList());
            thinking.add("按预算 ≤ ¥" + session.budgetMax + " 过滤后剩余 " + products.size() + " 件");
        } else if (session.budgetMax != null) {
            thinking.add("用户不限预算，跳过价格过滤");
        }
        if (!products.isEmpty()) {
            thinking.add("对 " + products.size() + " 件候选商品进行综合评分（折扣力度 + 库存 + 销量 + 场景匹配 + 偏好匹配 + 历史关联 + 优惠券适配）");
        }
        products.sort((a, b) -> Integer.compare(score(b, session, context), score(a, session, context)));
        List<Product> top = products.stream().limit(5).collect(Collectors.toList());
        if (!top.isEmpty()) {
            thinking.add("Top1「" + top.get(0).getName() + "」评分最高：¥" + String.format("%.2f", safePrice(top.get(0).getSeckillPrice() != null ? top.get(0).getSeckillPrice() : 0L)) + "，库存 " + (top.get(0).getStock() != null ? top.get(0).getStock() : 0) + " 件");
        }
        return top.stream().map(p -> recommendationItem(p, session, context)).collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildRecommendations(UserSession session, RecommendationContext context) {
        List<Product> products = productRepository.findAll().stream().filter(p -> p.getStatus() != null && p.getStatus() == 1).filter(p -> p.getStock() != null && p.getStock() > 0).collect(Collectors.toList());
        if (session.preferredCategory != null && session.preferredCategory.contains("数码")) products = products.stream().filter(p -> containsAny((p.getName() + " " + Objects.toString(p.getDescription(), "")).toLowerCase(Locale.ROOT), "手机", "数码", "耳机", "相机", "iphone", "华为", "小米", "荣耀", "oppo", "vivo")).collect(Collectors.toList());
        if (session.preferredCategory != null && session.preferredCategory.contains("电脑")) products = products.stream().filter(p -> containsAny((p.getName() + " " + Objects.toString(p.getDescription(), "")).toLowerCase(Locale.ROOT), "电脑", "笔记本", "办公", "平板", "显示器", "键盘", "鼠标", "macbook", "游戏本", "轻薄本")).collect(Collectors.toList());
        if (session.preferredCategory != null && session.preferredCategory.contains("家居")) products = products.stream().filter(p -> containsAny((p.getName() + " " + Objects.toString(p.getDescription(), "")).toLowerCase(Locale.ROOT), "家居", "家电", "扫地", "空调", "净化", "门锁")).collect(Collectors.toList());
        if (session.budgetMax != null) {
            long budgetFen = session.budgetMax * 100L;
            products = products.stream().filter(p -> (p.getSeckillPrice() != null ? p.getSeckillPrice() : 0L) <= budgetFen).collect(Collectors.toList());
        }
        products.sort((a, b) -> Integer.compare(score(b, session, context), score(a, session, context)));
        return products.stream().limit(5).map(p -> recommendationItem(p, session, context)).collect(Collectors.toList());
    }

    private int score(Product product, UserSession session, RecommendationContext context) {
        String corpus = (Objects.toString(product.getName(), "") + " " + Objects.toString(product.getDescription(), "")).toLowerCase(Locale.ROOT);
        long seckillPrice = product.getSeckillPrice() != null ? product.getSeckillPrice() : 0L;
        long originalPrice = product.getOriginalPrice() != null ? product.getOriginalPrice() : Math.max(seckillPrice, 1L);
        int discount = originalPrice > 0 ? (int) ((originalPrice - seckillPrice) * 100 / Math.max(originalPrice, 1L)) : 0;
        int score = discount + Math.min(product.getStock() != null ? product.getStock() : 0, 20) + Math.min(product.getSalesCount() != null ? product.getSalesCount().intValue() : 0, 20);
        if (session.shoppingScenario != null && corpus.contains(session.shoppingScenario.toLowerCase(Locale.ROOT))) score += 18;
        for (String tag : session.preferenceTags) if (corpus.contains(tag.toLowerCase(Locale.ROOT))) score += 12;
        for (String keyword : context.historyKeywords) if (corpus.contains(keyword)) score += 8;
        if (context.bestCouponMinAmount != null && seckillPrice >= context.bestCouponMinAmount) score += 6;
        return score;
    }

    private Map<String, Object> recommendationItem(Product product, UserSession session, RecommendationContext context) {
        Map<String, Object> item = new LinkedHashMap<>();
        long seckillPrice = product.getSeckillPrice() != null ? product.getSeckillPrice() : 0L;
        long originalPrice = product.getOriginalPrice() != null ? product.getOriginalPrice() : Math.max(seckillPrice, 1L);
        int discount = originalPrice > 0 ? (int) ((originalPrice - seckillPrice) * 100 / Math.max(originalPrice, 1L)) : 0;
        item.put("id", product.getId());
        item.put("name", product.getName());
        item.put("seckillPrice", safePrice(seckillPrice));
        item.put("stock", product.getStock() != null ? product.getStock() : 0);
        item.put("discount", discount + "%");
        item.put("reason", reason(product, session, context, discount));
        return item;
    }

    private String reason(Product product, UserSession session, RecommendationContext context, int discount) {
        String corpus = (Objects.toString(product.getName(), "") + " " + Objects.toString(product.getDescription(), "")).toLowerCase(Locale.ROOT);
        if (session.shoppingScenario != null && corpus.contains(session.shoppingScenario.toLowerCase(Locale.ROOT))) return "更贴合您当前提到的「" + session.shoppingScenario + "」场景";
        for (String tag : session.preferenceTags) if (corpus.contains(tag.toLowerCase(Locale.ROOT))) return "命中您关注的「" + tag + "」偏好";
        for (String keyword : context.historyKeywords) if (corpus.contains(keyword)) return "和您历史下单偏好接近";
        if (discount >= 25) return "当前折扣力度不错，适合趁秒杀入手";
        return "当前库存和价格都比较稳，适合直接考虑";
    }

    private RecommendationContext buildContext(Long userId) {
        RecommendationContext context = new RecommendationContext();
        List<SeckillOrder> recentOrders = orderRepository.findByUserIdOrderByCreatedAtDesc(userId).stream().limit(5).collect(Collectors.toList());
        if (!recentOrders.isEmpty()) {
            Set<Long> productIds = recentOrders.stream().map(SeckillOrder::getProductId).collect(Collectors.toSet());
            Map<Long, Product> productMap = productRepository.findAllById(productIds).stream().collect(Collectors.toMap(Product::getId, p -> p));
            List<Product> orderedProducts = recentOrders.stream().map(order -> productMap.get(order.getProductId())).filter(Objects::nonNull).collect(Collectors.toList());
            context.recentOrderNames = orderedProducts.stream().map(Product::getName).distinct().limit(3).collect(Collectors.toList());
            String joined = String.join(" ", context.recentOrderNames).toLowerCase(Locale.ROOT);
            if (containsAny(joined, "电脑", "笔记本", "办公", "平板", "macbook")) context.historyCategoryHint = "电脑办公";
            if (containsAny(joined, "手机", "耳机", "相机", "iphone", "华为", "小米")) context.historyCategoryHint = "手机数码";
            if (containsAny(joined, "扫地", "空调", "净化", "家电", "家居")) context.historyCategoryHint = "智能家居";
            context.historyKeywords = orderedProducts.stream().flatMap(p -> List.of(Objects.toString(p.getName(), "").toLowerCase(Locale.ROOT)).stream()).map(name -> name.replaceAll("[^a-zA-Z0-9\u4e00-\u9fa5 ]", " ")).flatMap(name -> List.of(name.split("\\s+")).stream()).filter(token -> token.length() >= 2).limit(8).collect(Collectors.toCollection(LinkedHashSet::new));
        }
        List<UserCoupon> userCoupons = couponService.getUserCoupons(userId, "UNUSED");
        Instant now = Instant.now();
        for (UserCoupon userCoupon : userCoupons) {
            Coupon coupon = couponService.getCouponByUserCouponId(userCoupon.getId());
            if (coupon == null || (coupon.getEndTime() != null && now.isAfter(coupon.getEndTime()))) continue;
            context.couponSummaries.add(formatCoupon(coupon));
            long min = coupon.getMinAmount() != null ? coupon.getMinAmount() : 0L;
            if (context.bestCouponMinAmount == null || min < context.bestCouponMinAmount) context.bestCouponMinAmount = min;
            if (context.couponSummaries.size() >= 3) break;
        }
        return context;
    }

    private void updateProfile(String message, UserSession session) {
        String lower = message.toLowerCase(Locale.ROOT);
        if (containsAny(lower, "电脑", "笔记本", "办公", "平板", "游戏本", "轻薄本")) session.preferredCategory = "电脑办公";
        else if (containsAny(lower, "手机", "数码", "耳机", "相机", "iphone", "华为", "小米", "荣耀", "oppo", "vivo")) session.preferredCategory = "手机数码";
        if (containsAny(lower, "家居", "家电", "扫地", "空调", "净化", "门锁")) session.preferredCategory = "智能家居";
        if (containsAny(lower, "不限预算", "不限", "都可以", "无所谓")) { session.budgetMax = 999999; }
        Integer budget = extractBudget(message);
        if (budget != null) session.budgetMax = budget;
        if (containsAny(lower, "拍照", "摄影", "自拍")) session.shoppingScenario = "拍照";
        if (containsAny(lower, "游戏", "电竞", "性能")) session.shoppingScenario = "游戏";
        if (containsAny(lower, "办公", "学习", "上班")) session.shoppingScenario = "办公";
        if (containsAny(lower, "家用", "客厅", "全家")) session.shoppingScenario = "家用";
        if (containsAny(lower, "送人", "礼物")) session.shoppingScenario = "送人";
        if (containsAny(lower, "性价比", "划算", "便宜") && !session.preferenceTags.contains("性价比")) session.preferenceTags.add("性价比");
        if (containsAny(lower, "续航", "电池", "耐用") && !session.preferenceTags.contains("续航")) session.preferenceTags.add("续航");
        if (containsAny(lower, "拍照", "影像") && !session.preferenceTags.contains("拍照")) session.preferenceTags.add("拍照");
        if (containsAny(lower, "性能", "流畅", "游戏") && !session.preferenceTags.contains("性能")) session.preferenceTags.add("性能");
        if (containsAny(lower, "轻薄", "便携") && !session.preferenceTags.contains("轻薄")) session.preferenceTags.add("轻薄");
    }

    private Integer extractBudget(String message) {
        String text = message.toLowerCase(Locale.ROOT).replace("元", "").replace("块", "").replace("左右", "");
        Matcher kMatcher = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*k").matcher(text);
        if (kMatcher.find()) return (int) Math.round(Double.parseDouble(kMatcher.group(1)) * 1000);
        Matcher qianMatcher = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*千").matcher(text);
        if (qianMatcher.find()) return (int) Math.round(Double.parseDouble(qianMatcher.group(1)) * 1000);
        Matcher withinMatcher = Pattern.compile("(\\d{3,6})\\s*(以内|以下|不到|上下)").matcher(text);
        if (withinMatcher.find()) return Integer.parseInt(withinMatcher.group(1));
        Matcher plainMatcher = Pattern.compile("(?:预算|预算在|控制在|价格在|大概|差不多)\\s*(\\d{3,6})").matcher(text);
        if (plainMatcher.find()) return Integer.parseInt(plainMatcher.group(1));
        return null;
    }

    private ProductMatch findBestMatchingProduct(String message) {
        String query = message.toLowerCase(Locale.ROOT).trim();
        ProductMatch best = null;
        for (Product product : productRepository.findAll()) {
            String corpus = (Objects.toString(product.getName(), "") + " " + Objects.toString(product.getDescription(), "")).toLowerCase(Locale.ROOT);
            double score = 0;
            if (!query.isBlank() && (query.contains(Objects.toString(product.getName(), "").toLowerCase(Locale.ROOT)) || Objects.toString(product.getName(), "").toLowerCase(Locale.ROOT).contains(query))) score += 1;
            for (String token : query.split("\\s+")) if (token.length() >= 2 && corpus.contains(token)) score += 0.2;
            if (score > 0 && (best == null || score > best.confidence)) best = new ProductMatch(product.getId(), product.getName(), score);
        }
        return best != null && best.confidence >= 0.5 ? best : null;
    }

    private Integer extractRecommendationIndex(String message) {
        Matcher matcher = Pattern.compile("第\\s*([1-5])").matcher(message);
        if (matcher.find()) return Integer.parseInt(matcher.group(1));
        if (message.contains("第一个")) return 1;
        if (message.contains("第二个")) return 2;
        if (message.contains("第三个")) return 3;
        if (message.contains("第四个")) return 4;
        if (message.contains("第五个")) return 5;
        return null;
    }

    private int extractQuantity(String message, Intent intent) {
        if (intent != Intent.BUY_NOW) return 1;
        Matcher actionMatcher = Pattern.compile("(?:买|下单|来|要|拿|入手|抢)\\s*([1-5]|一|两|二|三|四|五)\\s*(?:个|件|台|部)").matcher(message);
        if (actionMatcher.find()) return parseCountToken(actionMatcher.group(1));
        Matcher unitMatcher = Pattern.compile("([1-5]|一|两|二|三|四|五)\\s*(?:个|件|台|部)").matcher(message);
        if (unitMatcher.find()) return parseCountToken(unitMatcher.group(1));
        if (containsAny(message, "来一个", "买一个", "来一件", "买一件", "来一台", "买一台", "来一部", "买一部")) return 1;
        return 1;
    }

     private boolean requiresBudget(String category) {
         return category != null && (category.contains("数码") || category.contains("电脑") || category.contains("家居") || category.contains("娱乐"));
     }

    private boolean requiresProduct(Intent intent) {
        return intent == Intent.QUERY_STOCK || intent == Intent.QUERY_PRICE || intent == Intent.BUY_NOW || intent == Intent.JOIN_WAITLIST || intent == Intent.GET_TICKET;
    }

    private boolean containsAny(String text, String... values) {
        for (String value : values) if (text.contains(value)) return true;
        return false;
    }

    private String getProductName(Long productId) {
        return productRepository.findById(productId).map(Product::getName).orElse("未知商品");
    }

    private double safePrice(Long priceFen) {
        return (priceFen != null ? priceFen : 0L) / 100.0;
    }

    private String normalizeMessage(String message) {
        return message == null ? "" : message.trim().replaceAll("[？?！!。。，,]", " ").replaceAll("\\s+", " ").trim();
    }

    private String formatOrderStatus(String status) {
        if (status == null) return "未知";
        return switch (status) {
            case "PENDING" -> "待支付 ⏰";
            case "PAID" -> "已支付 ✅";
            case "SHIPPED" -> "已发货 🚚";
            case "DELIVERED" -> "已送达 📦";
            case "CANCELLED" -> "已取消 ❌";
            default -> status;
        };
    }

    private String formatCoupon(Coupon coupon) {
        long minAmount = coupon.getMinAmount() != null ? coupon.getMinAmount() : 0L;
        if ("AMOUNT".equals(coupon.getType())) {
            long value = coupon.getValue() != null ? coupon.getValue() : 0L;
            return coupon.getName() + "（满" + String.format("%.0f", minAmount / 100.0) + "减" + String.format("%.0f", value / 100.0) + "）";
        }
        long value = coupon.getValue() != null ? coupon.getValue() : 100L;
        return coupon.getName() + "（满" + String.format("%.0f", minAmount / 100.0) + "打" + value + "折）";
    }

    private String profileSummary(UserSession session) {
        List<String> parts = new ArrayList<>();
        if (session.preferredCategory != null) parts.add(session.preferredCategory);
        if (session.budgetMax != null) parts.add(session.budgetMax >= 999999 ? "预算不限" : "预算 ≤ " + session.budgetMax + " 元");
        if (session.shoppingScenario != null) parts.add("用途=" + session.shoppingScenario);
        if (!session.preferenceTags.isEmpty()) parts.add("偏好=" + String.join("/", session.preferenceTags));
        return parts.isEmpty() ? "当前热门商品" : String.join("，", parts);
    }

    private AgentResponse clarify(UserSession session, String message) {
        beginFollowUp(session, Intent.RECOMMEND);
        return new AgentResponse(message, suggestions("推荐手机", "3000以内的电脑", "我的订单", "看看优惠券"), true, "CLARIFY");
    }

    private AgentResponse clarifyWithThinking(UserSession session, Intent pendingIntent, String message, List<String> thinking) {
        beginFollowUp(session, pendingIntent);
        return new AgentResponse(message, suggestions("推荐手机", "3000以内的电脑", "我的订单", "看看优惠券"), true, "CLARIFY", thinking);
    }

    private String intentLabel(Intent intent) {
        return switch (intent) {
            case QUERY_STOCK -> "查询库存";
            case QUERY_PRICE -> "查询价格";
            case BUY_NOW -> "立即购买";
            case JOIN_WAITLIST -> "加入候补";
            case GET_TICKET -> "获取票据";
            case QUERY_ORDERS -> "查看订单";
            case QUERY_COUPONS -> "查看优惠券";
            case RECOMMEND -> "商品推荐";
            case CLARIFY -> "需要澄清";
            case GREETING -> "问候";
            case HELP -> "帮助";
        };
    }

    private Intent resolvePendingIntent(Intent intent, String message, ExtractedEntities entities, UserSession session) {
        if (!session.awaitingClarification || session.pendingIntent == null) return intent;
        if (intent == Intent.GREETING || intent == Intent.HELP || intent == Intent.QUERY_ORDERS || intent == Intent.QUERY_COUPONS) return intent;
        if (containsAny(message, "不用了", "算了", "先这样", "取消")) {
            clearClarification(session);
            return Intent.CLARIFY;
        }
        if (requiresProduct(session.pendingIntent) && entities.productId != null) return session.pendingIntent;
        if (session.pendingIntent == Intent.RECOMMEND && hasRecommendationSignals(message)) return session.pendingIntent;
        return intent;
    }

    private boolean hasRecommendationSignals(String message) {
        String lower = message.toLowerCase(Locale.ROOT);
        return extractBudget(message) != null
                || containsAny(lower, "手机", "数码", "电脑", "笔记本", "办公", "平板", "家居", "家电", "扫地", "空调", "净化", "门锁")
                || containsAny(lower, "拍照", "摄影", "自拍", "游戏", "电竞", "性能", "办公", "学习", "家用", "送人", "礼物")
                || containsAny(lower, "性价比", "划算", "便宜", "续航", "电池", "耐用", "影像", "轻薄", "便携", "不限预算");
    }

    private void beginFollowUp(UserSession session, Intent pendingIntent) {
        session.awaitingClarification = true;
        session.pendingIntent = pendingIntent;
    }

    private void clearClarification(UserSession session) {
        session.awaitingClarification = false;
        session.pendingIntent = null;
    }

    private boolean isFollowUpIntent(String intent) {
        return "CLARIFY".equals(intent) || "RECOMMEND_GUIDE".equals(intent);
    }

    private int parseCountToken(String token) {
        return switch (token) {
            case "一" -> 1;
            case "两", "二" -> 2;
            case "三" -> 3;
            case "四" -> 4;
            case "五" -> 5;
            default -> Math.min(Integer.parseInt(token), 5);
        };
    }

    private Map<String, Object> suggestions(String... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("suggestions", Arrays.stream(values).filter(Objects::nonNull).collect(Collectors.toList()));
        return data;
    }

    private UserSession getOrCreateSession(String sessionId) {
        synchronized (sessions) {
            return sessions.computeIfAbsent(sessionId, key -> new UserSession());
        }
    }

    private static class UserSession {
        Long contextProductId;
        String contextProductName;
        Intent lastIntent;
        Intent pendingIntent;
        boolean awaitingClarification;
        String lastUserMessage;
        String preferredCategory;
        Integer budgetMax;
        String shoppingScenario;
        List<Long> lastRecommendationProductIds = new ArrayList<>();
        List<String> preferenceTags = new ArrayList<>();
        List<Map<String, String>> history = new ArrayList<>();

        void addHistory(String role, String content) {
            history.add(Map.of("role", role, "content", content));
            if (history.size() > 10) history.remove(0);
        }
    }

    private static class ExtractedEntities {
        Long productId;
        String productName;
        Integer quantity = 1;
    }

    private static class ProductMatch {
        Long productId;
        String productName;
        double confidence;

        ProductMatch(Long productId, String productName, double confidence) {
            this.productId = productId;
            this.productName = productName;
            this.confidence = confidence;
        }
    }

    private static class RecommendationContext {
        String historyCategoryHint;
        List<String> recentOrderNames = new ArrayList<>();
        Set<String> historyKeywords = new LinkedHashSet<>();
        List<String> couponSummaries = new ArrayList<>();
        Long bestCouponMinAmount;
    }

    public static class AgentResponse {
        private final String reply;
        private final Map<String, Object> data;
        private final boolean success;
        private final String intent;
        private final List<String> thinking;

        public AgentResponse(String reply, Map<String, Object> data, boolean success, String intent) {
            this(reply, data, success, intent, List.of());
        }

        public AgentResponse(String reply, Map<String, Object> data, boolean success, String intent, List<String> thinking) {
            this.reply = reply;
            this.data = data;
            this.success = success;
            this.intent = intent;
            this.thinking = thinking != null ? thinking : List.of();
        }

        public String getReply() { return reply; }
        public Map<String, Object> getData() { return data; }
        public boolean isSuccess() { return success; }
        public String getIntent() { return intent; }
        public List<String> getThinking() { return thinking; }
    }
}
