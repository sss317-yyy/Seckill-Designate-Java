package com.example.seckill.constant;

/**
 * Redis Key 常量：Token、库存、防重复秒杀、订单过期等
 */
public final class RedisKey {

    private static final String PREFIX = "seckill:";

    /** 用户 Token，value=userId，过期 2 小时 */
    public static String token(String token) {
        return PREFIX + "token:" + token;
    }

    public static final long TOKEN_EXPIRE_SECONDS = 2 * 3600;

    /** 用户 Token 反向索引：userId -> token，用于单端登录或踢人 */
    public static String userToken(Long userId) {
        return PREFIX + "user:token:" + userId;
    }

    /** 商品库存（预扣用），key=productId */
    public static String stock(Long productId) {
        return PREFIX + "stock:" + productId;
    }

    /** 商品信息缓存，30 分钟 */
    public static String product(Long productId) {
        return PREFIX + "product:" + productId;
    }

    public static final long PRODUCT_CACHE_SECONDS = 30 * 60;

    /** 秒杀开始前 10 分钟预热 */
    public static final long WARMUP_BEFORE_SECONDS = 10 * 60;

    /** 用户-商品 已秒杀记录（防重复），field=userId:productId 或 value set */
    public static String userSeckill(Long productId) {
        return PREFIX + "seckill:done:" + productId;
    }

    /** 订单超时未支付：key=orderNo，value=1，过期 30 分钟触发取消 */
    public static String orderExpire(String orderNo) {
        return PREFIX + "order:expire:" + orderNo;
    }

    public static final long ORDER_EXPIRE_SECONDS = 30 * 60;

    /** 注册分布式锁：同一手机号同时只能一个请求 */
    public static String registerLock(String phone) {
        return PREFIX + "lock:register:" + phone;
    }

    /** 扣减库存分布式锁 */
    public static String stockLock(Long productId) {
        return PREFIX + "lock:stock:" + productId;
    }

    /** 取消订单返还库存锁 */
    public static String returnStockLock(Long productId) {
        return PREFIX + "lock:return:stock:" + productId;
    }

    /** 每秒秒杀请求数（高并发 QPS）：key = metrics:req:秒级时间戳，TTL 120s */
    public static String metricsReq(long secondTs) {
        return PREFIX + "metrics:req:" + secondTs;
    }

    /** 每秒秒杀成功数：key = metrics:success:秒级时间戳，TTL 120s */
    public static String metricsSuccess(long secondTs) {
        return PREFIX + "metrics:success:" + secondTs;
    }

    /** 商品已抢件数（实时）：key = sold:productId */
    public static String soldCount(Long productId) {
        return PREFIX + "sold:" + productId;
    }

    /** 限流拒绝次数（总计数，可选按分钟重置） */
    public static final String LIMIT_REJECT_COUNT = PREFIX + "limit:reject:count";

    /** 缓存命中次数 */
    public static final String CACHE_HIT_COUNT = PREFIX + "cache:hit:count";
    /** 缓存未命中次数 */
    public static final String CACHE_MISS_COUNT = PREFIX + "cache:miss:count";

    /** 优惠券领取分布式锁 */
    public static String couponClaimLock(Long couponId) {
        return PREFIX + "lock:coupon:claim:" + couponId;
    }

    /** 用户积分 */
    public static String userPoints(Long userId) {
        return PREFIX + "user:points:" + userId;
    }

    /** 分类商品列表缓存 */
    public static String categoryProducts(Long categoryId) {
        return PREFIX + "category:products:" + categoryId;
    }

    /** 热门商品缓存 */
    public static final String HOT_PRODUCTS = PREFIX + "hot:products";

    /** 商品点赞数 */
    public static String productLikes(Long productId) {
        return PREFIX + "likes:" + productId;
    }

    /** 用户对商品的点赞记录（防重复） */
    public static String userLiked(Long productId) {
        return PREFIX + "liked:" + productId;
    }

    /** 正在点赞的用户数（实时） */
    public static String likingUsers(Long productId) {
        return PREFIX + "liking:" + productId;
    }

    /** 商品评论列表 */
    public static String productComments(Long productId) {
        return PREFIX + "comments:" + productId;
    }

    /** 实时评论计数 */
    public static String commentCount(Long productId) {
        return PREFIX + "comment:count:" + productId;
    }

    /** 商品初始库存（用于计算进度） */
    public static String initialStock(Long productId) {
        return PREFIX + "initial:stock:" + productId;
    }

    // ==================== 高并发抢红包 ====================
    /** 红包总金额（分） */
    public static String redPacketAmount(String packetId) {
        return PREFIX + "redpacket:amount:" + packetId;
    }
    /** 红包剩余个数 */
    public static String redPacketCount(String packetId) {
        return PREFIX + "redpacket:count:" + packetId;
    }
    /** 已抢红包用户集合 */
    public static String redPacketGrabbed(String packetId) {
        return PREFIX + "redpacket:grabbed:" + packetId;
    }
    /** 红包抢夺记录列表 */
    public static String redPacketRecords(String packetId) {
        return PREFIX + "redpacket:records:" + packetId;
    }
    /** 红包分布式锁 */
    public static String redPacketLock(String packetId) {
        return PREFIX + "lock:redpacket:" + packetId;
    }
    /** 活跃红包列表（有序集合，score=创建时间戳） */
    public static String activeRedPackets() {
        return PREFIX + "redpacket:active";
    }

    // ==================== 高并发排队系统 ====================
    /** 排队队列（有序集合，score=进入时间戳） */
    public static String queueWaiting(Long productId) {
        return PREFIX + "queue:waiting:" + productId;
    }
    /** 正在处理的用户集合 */
    public static String queueProcessing(Long productId) {
        return PREFIX + "queue:processing:" + productId;
    }
    /** 用户排队状态 */
    public static String queueUserStatus(Long productId, Long userId) {
        return PREFIX + "queue:status:" + productId + ":" + userId;
    }
    /** 排队分布式锁 */
    public static String queueLock(Long productId) {
        return PREFIX + "lock:queue:" + productId;
    }

    // ==================== 高并发预约抢购 ====================
    /** 预约用户集合 */
    public static String reservationUsers(Long productId) {
        return PREFIX + "reservation:users:" + productId;
    }
    /** 预约总人数 */
    public static String reservationCount(Long productId) {
        return PREFIX + "reservation:count:" + productId;
    }
    /** 用户预约记录 */
    public static String userReservations(Long userId) {
        return PREFIX + "user:reservations:" + userId;
    }

    // ==================== 库存预警与自动补货 ====================
    /** 单个商品的低库存预警阈值 */
    public static String inventoryLowStock(Long productId) {
        return PREFIX + "inventory:low:" + productId;
    }

    /** 单个商品的自动补货数量配置 */
    public static String inventoryRestockQuantity(Long productId) {
        return PREFIX + "inventory:restock:" + productId;
    }

    // ==================== 高并发实时竞价 ====================
    /** 商品当前最高价（分） */
    public static String auctionCurrentPrice(Long productId) {
        return PREFIX + "auction:price:" + productId;
    }
    /** 商品当前最高出价者 */
    public static String auctionHighestBidder(Long productId) {
        return PREFIX + "auction:bidder:" + productId;
    }
    /** 出价记录列表 */
    public static String auctionBidRecords(Long productId) {
        return PREFIX + "auction:records:" + productId;
    }
    /** 出价次数统计 */
    public static String auctionBidCount(Long productId) {
        return PREFIX + "auction:bidcount:" + productId;
    }
    /** 竞价分布式锁 */
    public static String auctionLock(Long productId) {
        return PREFIX + "lock:auction:" + productId;
    }
    /** 正在出价的用户数 */
    public static String auctionBiddingUsers(Long productId) {
        return PREFIX + "auction:bidding:" + productId;
    }

    // ==================== 排队资格票据化 ====================
    /** 用户购买资格票据（带TTL） */
    public static String queueTicket(Long productId, Long userId) {
        return PREFIX + "queue:ticket:" + productId + ":" + userId;
    }
    /** 票据批次号 */
    public static String queueTicketBatch(Long productId) {
        return PREFIX + "queue:ticket:batch:" + productId;
    }

    // ==================== 售罄候补机制 ====================
    /** 候补队列（有序集合，score=加入时间戳） */
    public static String waitlistQueue(Long productId) {
        return PREFIX + "waitlist:queue:" + productId;
    }
    /** 用户候补状态 */
    public static String waitlistUserStatus(Long productId, Long userId) {
        return PREFIX + "waitlist:status:" + productId + ":" + userId;
    }
    /** 候补分布式锁 */
    public static String waitlistLock(Long productId) {
        return PREFIX + "lock:waitlist:" + productId;
    }

    // ==================== AI 动态定价 ====================
    /** 商品动态价格（分） */
    public static String dynamicPrice(Long productId) {
        return PREFIX + "price:dynamic:" + productId;
    }
    /** 动态定价热度计数 */
    public static String priceHeatCounter(Long productId) {
        return PREFIX + "price:heat:" + productId;
    }
    /** 动态定价最后更新时间 */
    public static String priceLastUpdate(Long productId) {
        return PREFIX + "price:update:" + productId;
    }

    // ==================== 库存分批脉冲释放 ====================
    /** 已释放批次记录 */
    public static String stockReleasedBatches(Long productId) {
        return PREFIX + "stock:batches:" + productId;
    }
    /** 下一批次释放时间 */
    public static String stockNextReleaseTime(Long productId) {
        return PREFIX + "stock:next:" + productId;
    }
    /** 剩余待释放库存 */
    public static String stockPendingRelease(Long productId) {
        return PREFIX + "stock:pending:" + productId;
    }

    private RedisKey() {}
}
