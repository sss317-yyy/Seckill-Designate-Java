package com.example.seckill.service;

import com.example.seckill.entity.GroupBuy;
import com.example.seckill.entity.GroupBuyMember;
import com.example.seckill.entity.Product;
import com.example.seckill.entity.SeckillOrder;
import com.example.seckill.repository.GroupBuyMemberRepository;
import com.example.seckill.repository.GroupBuyRepository;
import com.example.seckill.repository.ProductRepository;
import com.example.seckill.repository.SeckillOrderRepository;
import com.example.seckill.util.SnowflakeIdGenerator;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 拼团服务：创建团单、参团、自动成团后批量生成订单。
 */
@Service
public class GroupBuyService {

    private final GroupBuyRepository groupBuyRepository;
    private final GroupBuyMemberRepository memberRepository;
    private final ProductRepository productRepository;
    private final SeckillOrderRepository orderRepository;
    private final SnowflakeIdGenerator snowflakeIdGenerator;
    private final RedissonClient redissonClient;

    public GroupBuyService(GroupBuyRepository groupBuyRepository,
                           GroupBuyMemberRepository memberRepository,
                           ProductRepository productRepository,
                           SeckillOrderRepository orderRepository,
                           SnowflakeIdGenerator snowflakeIdGenerator,
                           RedissonClient redissonClient) {
        this.groupBuyRepository = groupBuyRepository;
        this.memberRepository = memberRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.snowflakeIdGenerator = snowflakeIdGenerator;
        this.redissonClient = redissonClient;
    }

    /**
     * 创建拼团（成为团长）。
     */
    @Transactional
    public Map<String, Object> createGroup(Long userId, Long productId, Integer targetSize, Integer expireMinutes) {
        Map<String, Object> result = new HashMap<>();
        if (userId == null || productId == null) {
            result.put("success", false);
            result.put("message", "参数不能为空");
            return result;
        }
        if (targetSize == null || targetSize < 2 || targetSize > 20) {
            result.put("success", false);
            result.put("message", "拼团人数需在2~20之间");
            return result;
        }
        if (expireMinutes == null || expireMinutes < 10 || expireMinutes > 1440) {
            expireMinutes = 60;
        }
        Product product = productRepository.findById(productId).orElse(null);
        if (product == null || product.getStatus() == null || product.getStatus() != 1) {
            result.put("success", false);
            result.put("message", "商品不存在或已下架");
            return result;
        }

        Instant now = Instant.now();
        if (product.getSeckillEndTime() != null && now.isAfter(product.getSeckillEndTime())) {
            result.put("success", false);
            result.put("message", "活动已结束，无法发起拼团");
            return result;
        }

        GroupBuy group = new GroupBuy();
        group.setLeaderId(userId);
        group.setProductId(productId);
        group.setTargetSize(targetSize);
        group.setJoinedSize(1);
        group.setStatus("PENDING");
        group.setExpireAt(now.plus(expireMinutes, ChronoUnit.MINUTES));
        group = groupBuyRepository.save(group);

        GroupBuyMember leader = new GroupBuyMember();
        leader.setGroupId(group.getId());
        leader.setUserId(userId);
        memberRepository.save(leader);

        result.put("success", true);
        result.put("group", toDto(group, Collections.singletonList(userId)));
        return result;
    }

    /**
     * 参团。
     */
    @Transactional
    public Map<String, Object> joinGroup(Long groupId, Long userId) {
        Map<String, Object> result = new HashMap<>();
        GroupBuy group = groupBuyRepository.findById(groupId).orElse(null);
        if (group == null) {
            result.put("success", false);
            result.put("message", "拼团不存在");
            return result;
        }
        if (!"PENDING".equals(group.getStatus())) {
            result.put("success", false);
            result.put("message", "该拼团已结束");
            return result;
        }
        if (Instant.now().isAfter(group.getExpireAt())) {
            group.setStatus("FAILED");
            groupBuyRepository.save(group);
            result.put("success", false);
            result.put("message", "该拼团已过期");
            return result;
        }
        if (Objects.equals(group.getLeaderId(), userId)) {
            result.put("success", false);
            result.put("message", "团长无需重复参团");
            return result;
        }
        if (memberRepository.findByGroupIdAndUserId(groupId, userId).isPresent()) {
            result.put("success", false);
            result.put("message", "您已在该拼团中");
            return result;
        }
        if (group.getJoinedSize() >= group.getTargetSize()) {
            result.put("success", false);
            result.put("message", "该拼团已满员");
            return result;
        }

        GroupBuyMember member = new GroupBuyMember();
        member.setGroupId(groupId);
        member.setUserId(userId);
        memberRepository.save(member);

        group.setJoinedSize(group.getJoinedSize() + 1);
        boolean willComplete = group.getJoinedSize() >= group.getTargetSize();
        if (willComplete) {
            group.setStatus("SUCCESS");
        }
        groupBuyRepository.save(group);

        // 若刚好成团，尝试批量生成订单（用商品级锁保证库存安全）
        if (willComplete) {
            completeGroupAndCreateOrders(group);
        }

        List<Long> memberIds = memberRepository.findByGroupId(groupId).stream()
                .map(GroupBuyMember::getUserId)
                .collect(Collectors.toList());
        result.put("success", true);
        result.put("group", toDto(group, memberIds));
        return result;
    }

    /**
     * 用户维度查看自己发起/参与的拼团。
     */
    public List<Map<String, Object>> listMyGroups(Long userId) {
        List<GroupBuyMember> joined = memberRepository.findByUserIdOrderByCreatedAtDesc(userId);
        Map<Long, List<Long>> groupToUsers = new HashMap<>();
        for (GroupBuyMember m : joined) {
            groupToUsers.computeIfAbsent(m.getGroupId(), k -> new ArrayList<>()).add(m.getUserId());
        }
        List<GroupBuy> groups = groupBuyRepository.findAllById(groupToUsers.keySet());
        return groups.stream()
                .sorted(Comparator.comparing(GroupBuy::getCreatedAt).reversed())
                .map(g -> toDto(g, groupToUsers.getOrDefault(g.getId(), List.of())))
                .collect(Collectors.toList());
    }

    /**
     * 管理员/系统可调用：扫描已过期但仍为 PENDING 的拼团，标记为 FAILED。
     */
    @Transactional
    public int markExpiredGroupsFailed() {
        List<GroupBuy> expired = groupBuyRepository.findByStatusAndExpireAtBefore("PENDING", Instant.now());
        for (GroupBuy g : expired) {
            g.setStatus("FAILED");
        }
        groupBuyRepository.saveAll(expired);
        return expired.size();
    }

    @Transactional
    protected void completeGroupAndCreateOrders(GroupBuy group) {
        RLock lock = redissonClient.getLock("groupbuy:lock:product:" + group.getProductId());
        try {
            if (!lock.tryLock()) {
                return;
            }
            Product product = productRepository.findById(group.getProductId()).orElse(null);
            if (product == null || product.getStock() == null) {
                group.setStatus("FAILED");
                groupBuyRepository.save(group);
                return;
            }
            int need = group.getJoinedSize();
            if (product.getStock() < need) {
                group.setStatus("FAILED");
                groupBuyRepository.save(group);
                return;
            }
            int updated = productRepository.decreaseStock(group.getProductId(), need);
            if (updated == 0) {
                group.setStatus("FAILED");
                groupBuyRepository.save(group);
                return;
            }

            List<GroupBuyMember> members = memberRepository.findByGroupId(group.getId());
            long unitPrice = product.getSeckillPrice() != null ? product.getSeckillPrice() : 0L;
            for (GroupBuyMember m : members) {
                SeckillOrder order = new SeckillOrder();
                order.setOrderNo(snowflakeIdGenerator.nextIdStr());
                order.setUserId(m.getUserId());
                order.setProductId(group.getProductId());
                order.setQuantity(1);
                order.setTotalAmount(unitPrice);
                order.setPayStatus("PENDING");
                orderRepository.save(order);
            }
            group.setStatus("SUCCESS");
            groupBuyRepository.save(group);
        } catch (Exception e) {
            group.setStatus("FAILED");
            groupBuyRepository.save(group);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private Map<String, Object> toDto(GroupBuy group, List<Long> memberIds) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", group.getId());
        m.put("leaderId", group.getLeaderId());
        m.put("productId", group.getProductId());
        m.put("targetSize", group.getTargetSize());
        m.put("joinedSize", group.getJoinedSize());
        m.put("status", group.getStatus());
        m.put("expireAt", group.getExpireAt());
        m.put("createdAt", group.getCreatedAt());
        m.put("memberIds", memberIds != null ? memberIds : List.of());
        return m;
    }
}

