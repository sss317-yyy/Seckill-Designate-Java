package com.example.seckill.service;

import com.example.seckill.constant.RedisKey;
import com.example.seckill.repository.ProductRepository;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * 高级高并发场景服务：抢红包、排队系统、预约抢购、实时竞价
 */
@Service
public class AdvancedConcurrencyService {

    private final StringRedisTemplate redis;
    private final RedissonClient redisson;
    private final ProductRepository productRepository;
    private final SeckillService seckillService;

    public AdvancedConcurrencyService(StringRedisTemplate redis, RedissonClient redisson,
                                      ProductRepository productRepository,
                                      SeckillService seckillService) {
        this.redis = redis;
        this.redisson = redisson;
        this.productRepository = productRepository;
        this.seckillService = seckillService;
    }

    // ==================== 1. 高并发抢红包 ====================

    /**
     * 创建红包（管理员）
     * @param totalAmount 总金额（分）
     * @param count 红包个数
     * @return 红包ID
     */
    public Map<String, Object> createRedPacket(int totalAmount, int count) {
        Map<String, Object> result = new HashMap<>();
        try {
            if (totalAmount < count) {
                result.put("success", false);
                result.put("message", "总金额不能小于红包个数");
                return result;
            }
            String packetId = UUID.randomUUID().toString().substring(0, 12);
            
            redis.opsForValue().set(RedisKey.redPacketAmount(packetId), String.valueOf(totalAmount));
            redis.opsForValue().set(RedisKey.redPacketCount(packetId), String.valueOf(count));
            redis.expire(RedisKey.redPacketAmount(packetId), 1, TimeUnit.HOURS);
            redis.expire(RedisKey.redPacketCount(packetId), 1, TimeUnit.HOURS);
            redis.expire(RedisKey.redPacketGrabbed(packetId), 1, TimeUnit.HOURS);
            redis.expire(RedisKey.redPacketRecords(packetId), 1, TimeUnit.HOURS);
            
            // 添加到活跃红包列表
            redis.opsForZSet().add(RedisKey.activeRedPackets(), packetId, System.currentTimeMillis());
            redis.expire(RedisKey.activeRedPackets(), 2, TimeUnit.HOURS);

            result.put("success", true);
            result.put("packetId", packetId);
            result.put("totalAmount", totalAmount);
            result.put("count", count);
            result.put("message", "红包创建成功");
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "创建失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 抢红包（二倍均值算法）
     */
    public Map<String, Object> grabRedPacket(String packetId, Long userId, String nickname) {
        Map<String, Object> result = new HashMap<>();
        RLock lock = redisson.getLock(RedisKey.redPacketLock(packetId));
        try {
            // 检查是否已抢过
            Boolean grabbed = redis.opsForSet().isMember(RedisKey.redPacketGrabbed(packetId), String.valueOf(userId));
            if (Boolean.TRUE.equals(grabbed)) {
                result.put("success", false);
                result.put("message", "您已经抢过这个红包了");
                return result;
            }

            // 获取分布式锁
            if (!lock.tryLock(3, 10, TimeUnit.SECONDS)) {
                result.put("success", false);
                result.put("message", "系统繁忙，请重试");
                return result;
            }

            // 检查剩余红包
            String countStr = redis.opsForValue().get(RedisKey.redPacketCount(packetId));
            String amountStr = redis.opsForValue().get(RedisKey.redPacketAmount(packetId));
            if (countStr == null || amountStr == null) {
                result.put("success", false);
                result.put("message", "红包不存在或已过期");
                return result;
            }

            int remainCount = Integer.parseInt(countStr);
            int remainAmount = Integer.parseInt(amountStr);

            if (remainCount <= 0) {
                result.put("success", false);
                result.put("message", "红包已被抢完");
                return result;
            }

            // 二倍均值算法计算金额
            int amount;
            if (remainCount == 1) {
                amount = remainAmount;
            } else {
                int max = remainAmount / remainCount * 2;
                amount = new Random().nextInt(Math.max(max, 1)) + 1;
                amount = Math.min(amount, remainAmount - remainCount + 1);
            }

            // 更新 Redis
            redis.opsForValue().decrement(RedisKey.redPacketCount(packetId));
            redis.opsForValue().decrement(RedisKey.redPacketAmount(packetId), amount);
            redis.opsForSet().add(RedisKey.redPacketGrabbed(packetId), String.valueOf(userId));

            // 记录抢红包记录
            String record = String.format("%d|%s|%d|%d", userId, nickname != null ? nickname : "用户" + userId, amount, System.currentTimeMillis());
            redis.opsForList().leftPush(RedisKey.redPacketRecords(packetId), record);

            result.put("success", true);
            result.put("amount", amount);
            result.put("message", "恭喜抢到 " + String.format("%.2f", amount / 100.0) + " 元");
            result.put("remainCount", remainCount - 1);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "抢红包失败：" + e.getMessage());
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
        return result;
    }

    /**
     * 获取红包状态
     */
    public Map<String, Object> getRedPacketStatus(String packetId) {
        Map<String, Object> status = new HashMap<>();
        try {
            String countStr = redis.opsForValue().get(RedisKey.redPacketCount(packetId));
            String amountStr = redis.opsForValue().get(RedisKey.redPacketAmount(packetId));
            Long grabbedCount = redis.opsForSet().size(RedisKey.redPacketGrabbed(packetId));

            if (countStr == null) {
                status.put("exists", false);
                return status;
            }

            status.put("exists", true);
            status.put("remainCount", Integer.parseInt(countStr));
            status.put("remainAmount", Integer.parseInt(amountStr != null ? amountStr : "0"));
            status.put("grabbedCount", grabbedCount != null ? grabbedCount : 0);

            // 获取抢红包记录
            List<String> records = redis.opsForList().range(RedisKey.redPacketRecords(packetId), 0, 19);
            List<Map<String, Object>> recordList = new ArrayList<>();
            if (records != null) {
                for (String r : records) {
                    String[] parts = r.split("\\|", 4);
                    if (parts.length >= 4) {
                        Map<String, Object> rec = new HashMap<>();
                        rec.put("userId", Long.parseLong(parts[0]));
                        rec.put("nickname", parts[1]);
                        rec.put("amount", Integer.parseInt(parts[2]));
                        rec.put("timestamp", Long.parseLong(parts[3]));
                        recordList.add(rec);
                    }
                }
            }
            status.put("records", recordList);
        } catch (Exception e) {
            status.put("error", e.getMessage());
        }
        return status;
    }

    /**
     * 获取活跃红包列表（有剩余的红包）
     */
    public Map<String, Object> getActiveRedPackets() {
        Map<String, Object> result = new HashMap<>();
        try {
            Set<String> packetIds = redis.opsForZSet().reverseRange(RedisKey.activeRedPackets(), 0, 9);
            List<Map<String, Object>> activeList = new ArrayList<>();
            
            if (packetIds != null) {
                for (String packetId : packetIds) {
                    String countStr = redis.opsForValue().get(RedisKey.redPacketCount(packetId));
                    String amountStr = redis.opsForValue().get(RedisKey.redPacketAmount(packetId));
                    
                    // 只返回还有剩余的红包
                    if (countStr != null && Integer.parseInt(countStr) > 0) {
                        Map<String, Object> packet = new HashMap<>();
                        packet.put("packetId", packetId);
                        packet.put("remainCount", Integer.parseInt(countStr));
                        packet.put("remainAmount", amountStr != null ? Integer.parseInt(amountStr) : 0);
                        activeList.add(packet);
                    }
                }
            }
            
            result.put("success", true);
            result.put("packets", activeList);
            result.put("count", activeList.size());
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "获取活跃红包失败：" + e.getMessage());
            result.put("packets", new ArrayList<>());
        }
        return result;
    }

    // ==================== 2. 高并发排队系统 ====================

    /**
     * 加入排队
     */
    public Map<String, Object> joinQueue(Long productId, Long userId) {
        Map<String, Object> result = new HashMap<>();
        try {
            String queueKey = RedisKey.queueWaiting(productId);
            
            // 检查是否已在队列中
            Double score = redis.opsForZSet().score(queueKey, String.valueOf(userId));
            if (score != null) {
                Long rank = redis.opsForZSet().rank(queueKey, String.valueOf(userId));
                result.put("success", true);
                result.put("message", "您已在排队中");
                result.put("position", rank != null ? rank + 1 : 1);
                result.put("alreadyInQueue", true);
                return result;
            }

            // 加入队列
            double timestamp = System.currentTimeMillis();
            redis.opsForZSet().add(queueKey, String.valueOf(userId), timestamp);
            redis.expire(queueKey, 2, TimeUnit.HOURS);

            // 获取排队位置
            Long rank = redis.opsForZSet().rank(queueKey, String.valueOf(userId));
            Long totalWaiting = redis.opsForZSet().size(queueKey);

            result.put("success", true);
            result.put("message", "排队成功");
            result.put("position", rank != null ? rank + 1 : 1);
            result.put("totalWaiting", totalWaiting != null ? totalWaiting : 1);
            result.put("estimatedWaitTime", (rank != null ? rank + 1 : 1) * 3); // 假设每人3秒
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "排队失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 获取排队状态
     */
    public Map<String, Object> getQueueStatus(Long productId, Long userId) {
        Map<String, Object> status = new HashMap<>();
        try {
            String queueKey = RedisKey.queueWaiting(productId);
            String processingKey = RedisKey.queueProcessing(productId);

            // 检查是否在处理中
            Boolean isProcessing = redis.opsForSet().isMember(processingKey, String.valueOf(userId));
            if (Boolean.TRUE.equals(isProcessing)) {
                status.put("status", "processing");
                status.put("message", "轮到您了！请尽快完成操作");
                status.put("position", 0);
                return status;
            }

            // 检查排队位置
            Long rank = redis.opsForZSet().rank(queueKey, String.valueOf(userId));
            Long totalWaiting = redis.opsForZSet().size(queueKey);

            if (rank == null) {
                status.put("status", "not_in_queue");
                status.put("message", "您不在排队中");
                status.put("totalWaiting", totalWaiting != null ? totalWaiting : 0);
            } else {
                status.put("status", "waiting");
                status.put("position", rank + 1);
                status.put("totalWaiting", totalWaiting != null ? totalWaiting : 0);
                status.put("estimatedWaitTime", (rank + 1) * 3);
                status.put("message", "前面还有 " + rank + " 人");
            }
        } catch (Exception e) {
            status.put("error", e.getMessage());
        }
        return status;
    }

    /**
     * 离开排队
     */
    public Map<String, Object> leaveQueue(Long productId, Long userId) {
        Map<String, Object> result = new HashMap<>();
        try {
            redis.opsForZSet().remove(RedisKey.queueWaiting(productId), String.valueOf(userId));
            redis.opsForSet().remove(RedisKey.queueProcessing(productId), String.valueOf(userId));
            result.put("success", true);
            result.put("message", "已离开排队");
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "操作失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 处理队列（模拟叫号，每次放行N人）
     */
    public Map<String, Object> processQueue(Long productId, int batchSize) {
        Map<String, Object> result = new HashMap<>();
        RLock lock = redisson.getLock(RedisKey.queueLock(productId));
        try {
            if (!lock.tryLock(3, 10, TimeUnit.SECONDS)) {
                result.put("success", false);
                result.put("message", "系统繁忙");
                return result;
            }

            String queueKey = RedisKey.queueWaiting(productId);
            String processingKey = RedisKey.queueProcessing(productId);

            // 获取队首N人
            Set<String> topUsers = redis.opsForZSet().range(queueKey, 0, batchSize - 1);
            if (topUsers == null || topUsers.isEmpty()) {
                result.put("success", true);
                result.put("message", "队列为空");
                result.put("processedCount", 0);
                return result;
            }

            // 移动到处理中
            for (String userId : topUsers) {
                redis.opsForZSet().remove(queueKey, userId);
                redis.opsForSet().add(processingKey, userId);
            }
            redis.expire(processingKey, 5, TimeUnit.MINUTES);

            result.put("success", true);
            result.put("processedCount", topUsers.size());
            result.put("message", "已放行 " + topUsers.size() + " 人");
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "处理失败：" + e.getMessage());
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
        return result;
    }

    /**
     * 使用排队资格购买：仅当用户已被叫号（在 processing 中）时，可以以秒杀价下单该商品 1 件。
     * 成功后从处理中移除，避免重复使用资格。
     */
    public Map<String, Object> purchaseWithQueueQualification(Long productId, Long userId) {
        Map<String, Object> result = new HashMap<>();
        String processingKey = RedisKey.queueProcessing(productId);
        Boolean inProcessing = redis.opsForSet().isMember(processingKey, String.valueOf(userId));
        if (!Boolean.TRUE.equals(inProcessing)) {
            result.put("success", false);
            result.put("message", "您还未轮到，或购买资格已过期，请重新排队");
            return result;
        }
        SeckillService.SeckillResult sr = seckillService.trySeckill(userId, productId, 1);
        if (sr.success) {
            redis.opsForSet().remove(processingKey, String.valueOf(userId));
            result.put("success", true);
            result.put("message", sr.message != null ? sr.message : "购买成功，请到我的订单查看");
        } else {
            result.put("success", false);
            result.put("message", sr.message != null ? sr.message : "购买失败");
        }
        return result;
    }

    // ==================== 3. 高并发预约抢购 ====================

    /**
     * 预约商品
     */
    public Map<String, Object> reserveProduct(Long productId, Long userId) {
        Map<String, Object> result = new HashMap<>();
        try {
            String usersKey = RedisKey.reservationUsers(productId);
            
            // 检查是否已预约
            Boolean isMember = redis.opsForSet().isMember(usersKey, String.valueOf(userId));
            if (Boolean.TRUE.equals(isMember)) {
                result.put("success", false);
                result.put("message", "您已预约过该商品");
                result.put("alreadyReserved", true);
                return result;
            }

            // 添加预约
            redis.opsForSet().add(usersKey, String.valueOf(userId));
            redis.expire(usersKey, 7, TimeUnit.DAYS);
            redis.opsForValue().increment(RedisKey.reservationCount(productId));

            // 记录用户预约
            redis.opsForSet().add(RedisKey.userReservations(userId), String.valueOf(productId));
            redis.expire(RedisKey.userReservations(userId), 7, TimeUnit.DAYS);

            Long totalReserved = redis.opsForSet().size(usersKey);

            result.put("success", true);
            result.put("message", "预约成功，开抢时将提醒您");
            result.put("totalReserved", totalReserved != null ? totalReserved : 1);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "预约失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 取消预约
     */
    public Map<String, Object> cancelReservation(Long productId, Long userId) {
        Map<String, Object> result = new HashMap<>();
        try {
            redis.opsForSet().remove(RedisKey.reservationUsers(productId), String.valueOf(userId));
            redis.opsForSet().remove(RedisKey.userReservations(userId), String.valueOf(productId));
            redis.opsForValue().decrement(RedisKey.reservationCount(productId));

            result.put("success", true);
            result.put("message", "已取消预约");
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "取消失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 获取预约状态
     */
    public Map<String, Object> getReservationStatus(Long productId, Long userId) {
        Map<String, Object> status = new HashMap<>();
        try {
            Boolean isReserved = redis.opsForSet().isMember(RedisKey.reservationUsers(productId), String.valueOf(userId));
            Long totalReserved = redis.opsForSet().size(RedisKey.reservationUsers(productId));

            status.put("isReserved", Boolean.TRUE.equals(isReserved));
            status.put("totalReserved", totalReserved != null ? totalReserved : 0);
        } catch (Exception e) {
            status.put("error", e.getMessage());
        }
        return status;
    }

    /**
     * 获取用户的所有预约
     */
    public List<Long> getUserReservations(Long userId) {
        List<Long> productIds = new ArrayList<>();
        try {
            Set<String> members = redis.opsForSet().members(RedisKey.userReservations(userId));
            if (members != null) {
                for (String m : members) {
                    productIds.add(Long.parseLong(m));
                }
            }
        } catch (Exception ignored) {}
        return productIds;
    }

    // ==================== 4. 高并发实时竞价 ====================

    /**
     * 开始竞价（设置起拍价）
     */
    public Map<String, Object> startAuction(Long productId, int startPrice) {
        Map<String, Object> result = new HashMap<>();
        try {
            redis.opsForValue().set(RedisKey.auctionCurrentPrice(productId), String.valueOf(startPrice));
            redis.opsForValue().set(RedisKey.auctionHighestBidder(productId), "0");
            redis.opsForValue().set(RedisKey.auctionBidCount(productId), "0");
            
            // 设置2小时过期
            redis.expire(RedisKey.auctionCurrentPrice(productId), 2, TimeUnit.HOURS);
            redis.expire(RedisKey.auctionHighestBidder(productId), 2, TimeUnit.HOURS);
            redis.expire(RedisKey.auctionBidCount(productId), 2, TimeUnit.HOURS);
            redis.expire(RedisKey.auctionBidRecords(productId), 2, TimeUnit.HOURS);

            result.put("success", true);
            result.put("message", "竞价已开始");
            result.put("startPrice", startPrice);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "开始竞价失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 出价
     */
    public Map<String, Object> placeBid(Long productId, Long userId, String nickname, int bidPrice) {
        Map<String, Object> result = new HashMap<>();
        RLock lock = redisson.getLock(RedisKey.auctionLock(productId));
        try {
            // 记录正在出价
            redis.opsForSet().add(RedisKey.auctionBiddingUsers(productId), String.valueOf(userId));
            redis.expire(RedisKey.auctionBiddingUsers(productId), 30, TimeUnit.SECONDS);

            if (!lock.tryLock(3, 10, TimeUnit.SECONDS)) {
                result.put("success", false);
                result.put("message", "系统繁忙，请重试");
                return result;
            }

            // 获取当前最高价
            String currentPriceStr = redis.opsForValue().get(RedisKey.auctionCurrentPrice(productId));
            if (currentPriceStr == null) {
                result.put("success", false);
                result.put("message", "竞价尚未开始");
                return result;
            }

            int currentPrice = Integer.parseInt(currentPriceStr);
            
            // 检查出价是否高于当前价
            if (bidPrice <= currentPrice) {
                result.put("success", false);
                result.put("message", "出价必须高于当前价 " + String.format("%.2f", currentPrice / 100.0) + " 元");
                result.put("currentPrice", currentPrice);
                return result;
            }

            // 更新最高价和出价者
            redis.opsForValue().set(RedisKey.auctionCurrentPrice(productId), String.valueOf(bidPrice));
            redis.opsForValue().set(RedisKey.auctionHighestBidder(productId), String.valueOf(userId));
            redis.opsForValue().increment(RedisKey.auctionBidCount(productId));

            // 记录出价历史
            String record = String.format("%d|%s|%d|%d", userId, nickname != null ? nickname : "用户" + userId, bidPrice, System.currentTimeMillis());
            redis.opsForList().leftPush(RedisKey.auctionBidRecords(productId), record);
            redis.opsForList().trim(RedisKey.auctionBidRecords(productId), 0, 99);

            result.put("success", true);
            result.put("message", "出价成功！当前最高价 " + String.format("%.2f", bidPrice / 100.0) + " 元");
            result.put("currentPrice", bidPrice);
            result.put("isHighest", true);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "出价失败：" + e.getMessage());
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
            // 移除正在出价状态
            new Thread(() -> {
                try {
                    Thread.sleep(2000);
                    redis.opsForSet().remove(RedisKey.auctionBiddingUsers(productId), String.valueOf(userId));
                } catch (Exception ignored) {}
            }).start();
        }
        return result;
    }

    /**
     * 获取竞价状态（含商品信息，便于前端展示「正在竞价 xxx 商品」）
     */
    public Map<String, Object> getAuctionStatus(Long productId) {
        Map<String, Object> status = new HashMap<>();
        try {
            status.put("productId", productId);
            productRepository.findById(productId).ifPresent(p -> {
                status.put("productName", p.getName());
                status.put("seckillPrice", p.getSeckillPrice() != null ? p.getSeckillPrice().intValue() : 0);
            });
            if (!status.containsKey("productName")) {
                status.put("productName", "商品#" + productId);
                status.put("seckillPrice", 0);
            }

            String currentPriceStr = redis.opsForValue().get(RedisKey.auctionCurrentPrice(productId));
            String highestBidderStr = redis.opsForValue().get(RedisKey.auctionHighestBidder(productId));
            String bidCountStr = redis.opsForValue().get(RedisKey.auctionBidCount(productId));
            Long biddingCount = redis.opsForSet().size(RedisKey.auctionBiddingUsers(productId));

            if (currentPriceStr == null) {
                status.put("active", false);
                status.put("message", "竞价尚未开始");
                return status;
            }

            status.put("active", true);
            status.put("currentPrice", Integer.parseInt(currentPriceStr));
            status.put("highestBidder", highestBidderStr != null ? Long.parseLong(highestBidderStr) : 0);
            status.put("bidCount", bidCountStr != null ? Integer.parseInt(bidCountStr) : 0);
            status.put("biddingCount", biddingCount != null ? biddingCount : 0);

            List<String> records = redis.opsForList().range(RedisKey.auctionBidRecords(productId), 0, 19);
            List<Map<String, Object>> recordList = new ArrayList<>();
            if (records != null) {
                for (String r : records) {
                    String[] parts = r.split("\\|", 4);
                    if (parts.length >= 4) {
                        Map<String, Object> rec = new HashMap<>();
                        rec.put("userId", Long.parseLong(parts[0]));
                        rec.put("nickname", parts[1]);
                        rec.put("price", Integer.parseInt(parts[2]));
                        rec.put("timestamp", Long.parseLong(parts[3]));
                        recordList.add(rec);
                    }
                }
            }
            status.put("records", recordList);
        } catch (Exception e) {
            status.put("error", e.getMessage());
        }
        return status;
    }
}
