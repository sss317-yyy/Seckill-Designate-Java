package com.example.seckill.config;

import com.example.seckill.entity.Category;
import com.example.seckill.entity.Product;
import com.example.seckill.entity.User;
import com.example.seckill.repository.CategoryRepository;
import com.example.seckill.repository.ProductRepository;
import com.example.seckill.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

/**
 * 应用启动时：清理 Redis 秒杀相关旧数据、初始化示例商品、分类和测试用户。
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final StringRedisTemplate redis;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public DataInitializer(ProductRepository productRepository, CategoryRepository categoryRepository,
                           UserRepository userRepository, StringRedisTemplate redis) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.userRepository = userRepository;
        this.redis = redis;
    }

    @Override
    public void run(String... args) {
        clearRedisSeckillData();
        initCategories();
        initProducts();
        extendExistingProductWindows();
        initTestUsers();
    }

    private void clearRedisSeckillData() {
        try {
            Set<String> keys = redis.keys("seckill:seckill:done:*");
            if (keys != null && !keys.isEmpty()) {
                redis.delete(keys);
                System.out.println("[DataInitializer] 清理了 " + keys.size() + " 个秒杀防重复 key");
            }
            Set<String> stockKeys = redis.keys("seckill:stock:*");
            if (stockKeys != null && !stockKeys.isEmpty()) {
                redis.delete(stockKeys);
                System.out.println("[DataInitializer] 清理了 " + stockKeys.size() + " 个库存缓存 key");
            }
            Set<String> productKeys = redis.keys("seckill:product:*");
            if (productKeys != null && !productKeys.isEmpty()) {
                redis.delete(productKeys);
                System.out.println("[DataInitializer] 清理了 " + productKeys.size() + " 个商品缓存 key");
            }
            Set<String> limitKeys = redis.keys("seckill:limit:*");
            if (limitKeys != null && !limitKeys.isEmpty()) {
                redis.delete(limitKeys);
            }
        } catch (Exception e) {
            System.err.println("[DataInitializer] Redis清理失败（可能Redis未运行）: " + e.getMessage());
        }
    }

    private void initProducts() {
        if (productRepository.count() > 0) return;

        Instant now = Instant.now();
        Instant start = now.minus(1, ChronoUnit.HOURS);
        Instant end = now.plus(30, ChronoUnit.DAYS);

        productRepository.save(product("无线蓝牙耳机 高音质降噪", 99, 9900L, 19900L, start, end));
        productRepository.save(product("智能手表 运动健康监测", 50, 29900L, 49900L, start, end));
        productRepository.save(product("便携充电宝 20000mAh", 200, 5900L, 9900L, start, end));
        productRepository.save(product("机械键盘 青轴背光", 30, 19900L, 29900L, start, end));
        productRepository.save(product("保温杯 316不锈钢", 150, 6900L, 12900L, start, end));
        productRepository.save(product("颈枕 记忆棉护颈", 80, 3900L, 7900L, start, end));
        productRepository.save(product("USB-C 扩展坞 10合1", 60, 15900L, 25900L, start, end));
        productRepository.save(product("降噪耳塞 睡眠专用", 120, 2900L, 5900L, start, end));

        System.out.println("[DataInitializer] 已插入 8 条示例秒杀商品");
    }

    private void extendExistingProductWindows() {
        Instant now = Instant.now();
        Instant minimumEnd = now.plus(30, ChronoUnit.DAYS);
        List<Product> products = productRepository.findAll();
        int updated = 0;
        for (Product product : products) {
            boolean changed = false;
            if (product.getSeckillStartTime() == null) {
                product.setSeckillStartTime(now.minus(1, ChronoUnit.HOURS));
                changed = true;
            }
            if (product.getSeckillEndTime() == null || product.getSeckillEndTime().isBefore(minimumEnd)) {
                product.setSeckillEndTime(minimumEnd);
                changed = true;
            }
            if (product.getSeckillStartTime() != null && product.getSeckillEndTime() != null
                    && !product.getSeckillEndTime().isAfter(product.getSeckillStartTime())) {
                product.setSeckillEndTime(product.getSeckillStartTime().plus(30, ChronoUnit.DAYS));
                changed = true;
            }
            if (changed) {
                productRepository.save(product);
                updated++;
            }
        }
        if (updated > 0) {
            System.out.println("[DataInitializer] 已延长 " + updated + " 个商品的秒杀时间窗口");
        }
    }

    private void initCategories() {
        if (categoryRepository.count() > 0) return;

        categoryRepository.save(category("数码电子", "📱", 100));
        categoryRepository.save(category("家居生活", "🏠", 90));
        categoryRepository.save(category("运动户外", "⚽", 80));
        categoryRepository.save(category("美妆护肤", "💄", 70));
        categoryRepository.save(category("食品饮料", "🍔", 60));

        System.out.println("[DataInitializer] 已插入 5 个商品分类");
    }

    private void initTestUsers() {
        // 创建测试用户（如果不存在）
        createUserIfNotExists("13800000001", "123456", "测试用户A", "USER");
        createUserIfNotExists("13800000002", "123456", "测试用户B", "USER");
        createUserIfNotExists("13800000003", "123456", "测试用户C", "USER");
        createUserIfNotExists("13900000001", "admin123", "管理员", "ADMIN");

        System.out.println("[DataInitializer] 测试账号已就绪:");
        System.out.println("  普通用户: 13800000001 / 123456");
        System.out.println("  普通用户: 13800000002 / 123456");
        System.out.println("  普通用户: 13800000003 / 123456");
        System.out.println("  管理员:   13900000001 / admin123 (管理员密钥: seckill2026)");
    }

    private void createUserIfNotExists(String phone, String password, String nickname, String role) {
        if (!userRepository.existsByPhone(phone)) {
            User user = new User();
            user.setPhone(phone);
            user.setPassword(passwordEncoder.encode(password));
            user.setNickname(nickname);
            user.setRole(role);
            user.setPoints(1000L);
            user.setLevel(1);
            userRepository.save(user);
        }
    }

    private static Product product(String name, int stock, long seckillPrice, long originalPrice,
                                   Instant start, Instant end) {
        Product p = new Product();
        p.setName(name);
        p.setStock(stock);
        p.setStatus(1);
        p.setSeckillPrice(seckillPrice);
        p.setOriginalPrice(originalPrice);
        p.setSeckillStartTime(start);
        p.setSeckillEndTime(end);
        return p;
    }

    private static Category category(String name, String icon, int sortOrder) {
        Category c = new Category();
        c.setName(name);
        c.setIcon(icon);
        c.setSortOrder(sortOrder);
        c.setStatus(1);
        return c;
    }
}
