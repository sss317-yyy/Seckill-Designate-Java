package com.example.seckill.service;

import com.example.seckill.constant.RedisKey;
import com.example.seckill.entity.Coupon;
import com.example.seckill.entity.UserCoupon;
import com.example.seckill.repository.CouponRepository;
import com.example.seckill.repository.UserCouponRepository;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;


/**
 * 优惠券服务：领券、使用、查询
 */
@Service
public class CouponService {

    private final CouponRepository couponRepository;
    private final UserCouponRepository userCouponRepository;
    private final RedissonClient redisson;

    public CouponService(CouponRepository couponRepository, UserCouponRepository userCouponRepository,
                         RedissonClient redisson) {
        this.couponRepository = couponRepository;
        this.userCouponRepository = userCouponRepository;
        this.redisson = redisson;
    }

    /** 获取当前可领取的优惠券列表 */
    public List<Coupon> getAvailableCoupons() {
        Instant now = Instant.now();
        return couponRepository.findByStatusAndStartTimeBeforeAndEndTimeAfterOrderByCreatedAtDesc(1, now, now);
    }

    /** 获取所有优惠券（管理员） */
    public List<Coupon> getAllCoupons() {
        return couponRepository.findAll();
    }

    /** 用户领取优惠券 */
    @Transactional
    public ClaimResult claimCoupon(Long userId, Long couponId) {
        Optional<Coupon> couponOpt = couponRepository.findById(couponId);
        if (couponOpt.isEmpty()) {
            return ClaimResult.fail("优惠券不存在");
        }
        Coupon coupon = couponOpt.get();

        // 检查优惠券状态
        if (coupon.getStatus() != 1) {
            return ClaimResult.fail("优惠券已下架");
        }
        Instant now = Instant.now();
        if (coupon.getStartTime() != null && now.isBefore(coupon.getStartTime())) {
            return ClaimResult.fail("优惠券活动未开始");
        }
        if (coupon.getEndTime() != null && now.isAfter(coupon.getEndTime())) {
            return ClaimResult.fail("优惠券活动已结束");
        }

        // 检查用户领取数量限制
        int claimed = userCouponRepository.countByUserIdAndCouponId(userId, couponId);
        if (claimed >= coupon.getLimitPerUser()) {
            return ClaimResult.fail("已达到领取上限");
        }

        // 分布式锁防止超领
        RLock lock = redisson.getLock(RedisKey.couponClaimLock(couponId));
        try {
            if (!lock.tryLock(3, 10, TimeUnit.SECONDS)) {
                return ClaimResult.fail("系统繁忙，请稍后重试");
            }

            // 再次检查库存
            Coupon fresh = couponRepository.findById(couponId).orElse(null);
            if (fresh == null || fresh.getUsedCount() >= fresh.getTotalCount()) {
                return ClaimResult.fail("优惠券已领完");
            }

            // 扣减库存
            int updated = couponRepository.incrementUsedCount(couponId);
            if (updated == 0) {
                return ClaimResult.fail("优惠券已领完");
            }

            // 创建用户优惠券记录
            UserCoupon uc = new UserCoupon();
            uc.setUserId(userId);
            uc.setCouponId(couponId);
            uc.setStatus("UNUSED");
            userCouponRepository.save(uc);

            return ClaimResult.success("领取成功");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ClaimResult.fail("系统繁忙");
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /** 获取用户的优惠券列表 */
    public List<UserCoupon> getUserCoupons(Long userId, String status) {
        if (status != null && !status.isEmpty()) {
            return userCouponRepository.findByUserIdAndStatusOrderByClaimedAtDesc(userId, status);
        }
        return userCouponRepository.findByUserIdOrderByClaimedAtDesc(userId);
    }

    /** 使用优惠券 */
    @Transactional
    public boolean useCoupon(Long userCouponId, Long userId, String orderNo) {
        Optional<UserCoupon> ucOpt = userCouponRepository.findByIdAndUserIdAndStatus(userCouponId, userId, "UNUSED");
        if (ucOpt.isEmpty()) {
            return false;
        }
        UserCoupon uc = ucOpt.get();

        // 检查优惠券是否过期
        Optional<Coupon> couponOpt = couponRepository.findById(uc.getCouponId());
        if (couponOpt.isEmpty()) {
            return false;
        }
        Coupon coupon = couponOpt.get();
        Instant now = Instant.now();
        if (coupon.getEndTime() != null && now.isAfter(coupon.getEndTime())) {
            uc.setStatus("EXPIRED");
            userCouponRepository.save(uc);
            return false;
        }

        uc.setStatus("USED");
        uc.setUsedOrderNo(orderNo);
        uc.setUsedAt(now);
        userCouponRepository.save(uc);
        return true;
    }

    /** 根据用户优惠券ID获取优惠券详情 */
    public Coupon getCouponByUserCouponId(Long userCouponId) {
        return userCouponRepository.findById(userCouponId)
                .flatMap(uc -> couponRepository.findById(uc.getCouponId()))
                .orElse(null);
    }

    /**
     * 计算订单可抵扣金额（校验用户、状态、门槛、有效期）。
     * @return 抵扣金额（分），若不满足条件返回 empty
     */
    public Optional<Long> getDiscountForOrder(Long userCouponId, Long userId, long orderAmountFen) {
        Optional<UserCoupon> ucOpt = userCouponRepository.findByIdAndUserIdAndStatus(userCouponId, userId, "UNUSED");
        if (ucOpt.isEmpty()) return Optional.empty();
        Optional<Coupon> cOpt = couponRepository.findById(ucOpt.get().getCouponId());
        if (cOpt.isEmpty()) return Optional.empty();
        Coupon c = cOpt.get();
        Instant now = Instant.now();
        if (c.getEndTime() != null && now.isAfter(c.getEndTime())) return Optional.empty();
        long min = c.getMinAmount() != null ? c.getMinAmount() : 0L;
        if (orderAmountFen < min) return Optional.empty();
        long discount = c.calculateDiscount(orderAmountFen);
        return Optional.of(discount);
    }

    /** 保存优惠券（管理员） */
    public Coupon saveCoupon(Coupon coupon) {
        return couponRepository.save(coupon);
    }

    public static class ClaimResult {
        public boolean success;
        public String message;

        public static ClaimResult success(String msg) {
            ClaimResult r = new ClaimResult();
            r.success = true;
            r.message = msg;
            return r;
        }

        public static ClaimResult fail(String msg) {
            ClaimResult r = new ClaimResult();
            r.success = false;
            r.message = msg;
            return r;
        }
    }
}
