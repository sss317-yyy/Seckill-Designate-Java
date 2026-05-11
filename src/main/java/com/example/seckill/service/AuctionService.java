package com.example.seckill.service;

import com.example.seckill.constant.RedisKey;
import com.example.seckill.entity.AuctionOrder;
import com.example.seckill.entity.AuctionProduct;
import com.example.seckill.repository.AuctionOrderRepository;
import com.example.seckill.repository.AuctionProductRepository;
import com.example.seckill.util.SnowflakeIdGenerator;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * 竞价业务：独立竞价商品（与秒杀商品分离）、结束时间到自动结束、最高出价者生成待付款订单。
 */
@Service
public class AuctionService {

    private final AuctionProductRepository auctionProductRepository;
    private final AuctionOrderRepository auctionOrderRepository;
    private final StringRedisTemplate redis;
    private final RedissonClient redisson;
    private final SnowflakeIdGenerator snowflake;

    public AuctionService(AuctionProductRepository auctionProductRepository,
                          AuctionOrderRepository auctionOrderRepository,
                          StringRedisTemplate redis, RedissonClient redisson,
                          SnowflakeIdGenerator snowflake) {
        this.auctionProductRepository = auctionProductRepository;
        this.auctionOrderRepository = auctionOrderRepository;
        this.redis = redis;
        this.redisson = redisson;
        this.snowflake = snowflake;
    }

    /** 管理员：创建竞价商品（上架即开始，到 endTime 自动结束） */
    @Transactional
    public Map<String, Object> createAuctionProduct(String name, String description, int startPrice, Instant endTime) {
        Map<String, Object> result = new HashMap<>();
        if (endTime == null || endTime.isBefore(Instant.now())) {
            result.put("success", false);
            result.put("message", "结束时间必须晚于当前时间");
            return result;
        }
        if (startPrice <= 0) {
            result.put("success", false);
            result.put("message", "起拍价必须大于0");
            return result;
        }
        AuctionProduct p = new AuctionProduct();
        p.setName(name != null ? name.trim() : "竞价商品");
        p.setDescription(description != null ? description.trim() : null);
        p.setStartPrice(startPrice);
        p.setEndTime(endTime);
        p.setStatus("ACTIVE");
        p = auctionProductRepository.save(p);
        initRedisForAuction(p.getId(), startPrice);
        result.put("success", true);
        result.put("message", "竞价商品已上架");
        result.put("id", p.getId());
        return result;
    }

    private void initRedisForAuction(Long auctionProductId, int startPrice) {
        // 清空该商品之前的竞价记录与正在出价集合，保证每个商品只拥有自己的记录
        redis.delete(RedisKey.auctionBidRecords(auctionProductId));
        redis.delete(RedisKey.auctionBiddingUsers(auctionProductId));
        redis.opsForValue().set(RedisKey.auctionCurrentPrice(auctionProductId), String.valueOf(startPrice));
        redis.opsForValue().set(RedisKey.auctionHighestBidder(auctionProductId), "0");
        redis.opsForValue().set(RedisKey.auctionBidCount(auctionProductId), "0");
        redis.expire(RedisKey.auctionCurrentPrice(auctionProductId), 7, TimeUnit.DAYS);
        redis.expire(RedisKey.auctionHighestBidder(auctionProductId), 7, TimeUnit.DAYS);
        redis.expire(RedisKey.auctionBidCount(auctionProductId), 7, TimeUnit.DAYS);
    }

    /** 管理员：清空指定商品的竞价记录（仅删除出价记录列表与正在出价集合，价格与计数不变） */
    public void clearBidRecords(Long auctionProductId) {
        redis.delete(RedisKey.auctionBidRecords(auctionProductId));
        redis.delete(RedisKey.auctionBiddingUsers(auctionProductId));
    }

    /** 管理员：列表（全部） */
    public List<AuctionProduct> listAll() {
        return auctionProductRepository.findAll().stream()
            .sorted(Comparator.comparing(AuctionProduct::getCreatedAt).reversed())
            .toList();
    }

    /** 用户：进行中的竞价商品（ACTIVE 且 endTime > now） */
    public List<AuctionProduct> listActive() {
        return auctionProductRepository.findByStatusAndEndTimeAfterOrderByEndTimeAsc("ACTIVE", Instant.now());
    }

    /** 获取竞价状态；若已到结束时间则先关闭再返回 */
    public Map<String, Object> getStatus(Long auctionProductId) {
        Map<String, Object> status = new HashMap<>();
        Optional<AuctionProduct> opt = auctionProductRepository.findById(auctionProductId);
        if (opt.isEmpty()) {
            status.put("exists", false);
            status.put("message", "竞价商品不存在");
            return status;
        }
        AuctionProduct p = opt.get();
        status.put("productId", p.getId());
        status.put("productName", p.getName());
        status.put("description", p.getDescription());
        status.put("startPrice", p.getStartPrice());
        status.put("endTime", p.getEndTime().toEpochMilli());

        if ("ENDED".equals(p.getStatus())) {
            status.put("active", false);
            status.put("ended", true);
            status.put("currentPrice", p.getHighestBidPrice() != null ? p.getHighestBidPrice() : p.getStartPrice());
            status.put("highestBidderId", p.getHighestBidderId());
            status.put("message", "竞价已结束");
            return status;
        }

        Instant now = Instant.now();
        if (!now.isBefore(p.getEndTime())) {
            closeAuction(auctionProductId);
            return getStatus(auctionProductId);
        }

        String currentPriceStr = redis.opsForValue().get(RedisKey.auctionCurrentPrice(auctionProductId));
        if (currentPriceStr == null) {
            redis.opsForValue().set(RedisKey.auctionCurrentPrice(auctionProductId), String.valueOf(p.getStartPrice()));
            redis.opsForValue().set(RedisKey.auctionHighestBidder(auctionProductId), "0");
            currentPriceStr = String.valueOf(p.getStartPrice());
        }
        String bidCountStr = redis.opsForValue().get(RedisKey.auctionBidCount(auctionProductId));
        Long biddingCount = redis.opsForSet().size(RedisKey.auctionBiddingUsers(auctionProductId));

        status.put("active", true);
        status.put("ended", false);
        status.put("currentPrice", Integer.parseInt(currentPriceStr));
        status.put("bidCount", bidCountStr != null ? Integer.parseInt(bidCountStr) : 0);
        status.put("biddingCount", biddingCount != null ? biddingCount : 0);

        List<String> records = redis.opsForList().range(RedisKey.auctionBidRecords(auctionProductId), 0, 19);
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
        return status;
    }

    /** 出价（仅当 ACTIVE 且未到结束时间） */
    public Map<String, Object> placeBid(Long auctionProductId, Long userId, String nickname, int bidPrice) {
        Map<String, Object> result = new HashMap<>();
        Optional<AuctionProduct> opt = auctionProductRepository.findById(auctionProductId);
        if (opt.isEmpty()) {
            result.put("success", false);
            result.put("message", "竞价商品不存在");
            return result;
        }
        AuctionProduct p = opt.get();
        if (!"ACTIVE".equals(p.getStatus())) {
            result.put("success", false);
            result.put("message", "该竞价已结束");
            return result;
        }
        if (!Instant.now().isBefore(p.getEndTime())) {
            result.put("success", false);
            result.put("message", "竞价已到结束时间，无法出价");
            return result;
        }

        RLock lock = redisson.getLock(RedisKey.auctionLock(auctionProductId));
        try {
            redis.opsForSet().add(RedisKey.auctionBiddingUsers(auctionProductId), String.valueOf(userId));
            redis.expire(RedisKey.auctionBiddingUsers(auctionProductId), 30, TimeUnit.SECONDS);

            if (!lock.tryLock(3, 10, TimeUnit.SECONDS)) {
                result.put("success", false);
                result.put("message", "系统繁忙，请重试");
                return result;
            }

            String currentPriceStr = redis.opsForValue().get(RedisKey.auctionCurrentPrice(auctionProductId));
            if (currentPriceStr == null) {
                redis.opsForValue().set(RedisKey.auctionCurrentPrice(auctionProductId), String.valueOf(p.getStartPrice()));
                redis.opsForValue().set(RedisKey.auctionHighestBidder(auctionProductId), "0");
                currentPriceStr = String.valueOf(p.getStartPrice());
            }
            int currentPrice = Integer.parseInt(currentPriceStr);
            if (bidPrice <= currentPrice) {
                result.put("success", false);
                result.put("message", "出价必须高于当前价 " + String.format("%.2f", currentPrice / 100.0) + " 元");
                result.put("currentPrice", currentPrice);
                return result;
            }

            redis.opsForValue().set(RedisKey.auctionCurrentPrice(auctionProductId), String.valueOf(bidPrice));
            redis.opsForValue().set(RedisKey.auctionHighestBidder(auctionProductId), String.valueOf(userId));
            redis.opsForValue().increment(RedisKey.auctionBidCount(auctionProductId));
            String record = String.format("%d|%s|%d|%d", userId, nickname != null ? nickname : "用户" + userId, bidPrice, System.currentTimeMillis());
            redis.opsForList().leftPush(RedisKey.auctionBidRecords(auctionProductId), record);
            redis.opsForList().trim(RedisKey.auctionBidRecords(auctionProductId), 0, 99);

            result.put("success", true);
            result.put("message", "出价成功！当前最高价 " + String.format("%.2f", bidPrice / 100.0) + " 元");
            result.put("currentPrice", bidPrice);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "出价失败：" + e.getMessage());
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock();
            new Thread(() -> {
                try {
                    Thread.sleep(2000);
                    redis.opsForSet().remove(RedisKey.auctionBiddingUsers(auctionProductId), String.valueOf(userId));
                } catch (Exception ignored) {}
            }).start();
        }
        return result;
    }

    /** 到点关闭竞价并为最高出价者生成待付款订单 */
    @Transactional
    public void closeAuction(Long auctionProductId) {
        Optional<AuctionProduct> opt = auctionProductRepository.findById(auctionProductId);
        if (opt.isEmpty()) return;
        AuctionProduct p = opt.get();
        if ("ENDED".equals(p.getStatus())) return;

        String priceStr = redis.opsForValue().get(RedisKey.auctionCurrentPrice(auctionProductId));
        String bidderStr = redis.opsForValue().get(RedisKey.auctionHighestBidder(auctionProductId));
        int price = priceStr != null ? Integer.parseInt(priceStr) : p.getStartPrice();
        long bidderId = bidderStr != null ? Long.parseLong(bidderStr) : 0;

        p.setStatus("ENDED");
        p.setHighestBidPrice(price);
        p.setHighestBidderId(bidderId > 0 ? bidderId : null);
        auctionProductRepository.save(p);

        if (bidderId > 0) {
            String orderNo = snowflake.nextIdStr();
            AuctionOrder order = new AuctionOrder();
            order.setOrderNo(orderNo);
            order.setUserId(bidderId);
            order.setAuctionProductId(p.getId());
            order.setProductName(p.getName());
            order.setTotalAmount((long) price);
            order.setPayStatus("PENDING");
            auctionOrderRepository.save(order);
        }
    }

    public Optional<AuctionOrder> findAuctionOrderByOrderNoAndUserId(String orderNo, Long userId) {
        return auctionOrderRepository.findByOrderNoAndUserId(orderNo, userId);
    }

    public Optional<AuctionOrder> findAuctionOrderByOrderNo(String orderNo) {
        return auctionOrderRepository.findByOrderNo(orderNo);
    }

    @Transactional
    public Optional<AuctionOrder> updateAuctionOrderPayStatus(String orderNo, String newStatus) {
        Optional<AuctionOrder> opt = auctionOrderRepository.findByOrderNo(orderNo);
        if (opt.isEmpty()) return Optional.empty();
        AuctionOrder o = opt.get();
        if ("PAID".equals(newStatus)) {
            o.setPayStatus("PAID");
            o.setPayTime(Instant.now());
        } else if ("CANCELLED".equals(newStatus)) {
            o.setPayStatus("CANCELLED");
        }
        auctionOrderRepository.save(o);
        return Optional.of(o);
    }

    public List<AuctionOrder> findAuctionOrdersByUserId(Long userId) {
        return auctionOrderRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }
}
