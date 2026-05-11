package com.example.seckill.service;

import com.example.seckill.entity.Product;
import com.example.seckill.entity.SeckillOrder;
import com.example.seckill.repository.ProductRepository;
import com.example.seckill.repository.SeckillOrderRepository;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 订单：用户端列表/详情；管理员端按支付状态筛选；乐观锁更新状态。
 */
@Service
public class OrderService {

    private final SeckillOrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final CouponService couponService;

    public OrderService(SeckillOrderRepository orderRepository, ProductRepository productRepository,
                        CouponService couponService) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.couponService = couponService;
    }

    public List<SeckillOrder> findByUserId(Long userId) {
        return orderRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public Optional<SeckillOrder> findByOrderNo(String orderNo) {
        return orderRepository.findByOrderNo(orderNo);
    }

    public Optional<SeckillOrder> findByOrderNoAndUserId(String orderNo, Long userId) {
        return orderRepository.findByOrderNo(orderNo).filter(o -> o.getUserId().equals(userId));
    }

    public List<SeckillOrder> findAllByPayStatus(String payStatus) {
        if (payStatus != null && !payStatus.isBlank()) {
            return orderRepository.findByPayStatusOrderByCreatedAtDesc(payStatus);
        }
        return orderRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    /** 乐观锁更新订单状态（支付/取消） */
    @Transactional
    public Optional<SeckillOrder> updatePayStatus(String orderNo, String newStatus) {
        SeckillOrder order = orderRepository.findByOrderNo(orderNo).orElse(null);
        if (order == null) return Optional.empty();
        if ("PAID".equals(newStatus)) {
            order.setPayStatus("PAID");
            order.setPayTime(java.time.Instant.now());
        } else if ("CANCELLED".equals(newStatus)) {
            order.setPayStatus("CANCELLED");
        }
        try {
            orderRepository.save(order);
            return Optional.of(order);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /**
     * 使用优惠券支付秒杀订单：校验券、计算抵扣、更新订单、核销券。
     * @return 成功返回订单，失败返回 empty（如券不可用、订单已支付等）
     */
    @Transactional
    public Optional<SeckillOrder> payWithCoupon(String orderNo, Long userId, Long userCouponId) {
        Optional<SeckillOrder> orderOpt = orderRepository.findByOrderNo(orderNo).filter(o -> o.getUserId().equals(userId));
        if (orderOpt.isEmpty()) return Optional.empty();
        SeckillOrder order = orderOpt.get();
        if (!"PENDING".equals(order.getPayStatus())) return Optional.empty();
        long orderAmount = order.getTotalAmount() != null ? order.getTotalAmount() : 0L;
        Optional<Long> discountOpt = couponService.getDiscountForOrder(userCouponId, userId, orderAmount);
        if (discountOpt.isEmpty()) return Optional.empty();
        long discount = discountOpt.get();
        long payAmount = Math.max(0L, orderAmount - discount);
        order.setCouponDiscount(discount);
        order.setUserCouponId(userCouponId);
        order.setPayAmount(payAmount);
        order.setPayStatus("PAID");
        order.setPayTime(java.time.Instant.now());
        orderRepository.save(order);
        couponService.useCoupon(userCouponId, userId, orderNo);
        return Optional.of(order);
    }
}
