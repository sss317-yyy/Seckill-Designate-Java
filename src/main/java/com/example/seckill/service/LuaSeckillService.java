package com.example.seckill.service;

import com.example.seckill.constant.RedisKey;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.Arrays;
import java.util.List;

/**
 * 使用Lua脚本实现原子扣库存
 * 相比分布式锁方案，性能更高，无锁竞争
 */
@Service
public class LuaSeckillService {

    private final StringRedisTemplate redis;
    private DefaultRedisScript<Long> seckillScript;

    public LuaSeckillService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @PostConstruct
    public void init() {
        seckillScript = new DefaultRedisScript<>();
        seckillScript.setScriptSource(new ResourceScriptSource(
                new ClassPathResource("lua/seckill_stock.lua")));
        seckillScript.setResultType(Long.class);
    }

    /**
     * 使用Lua脚本原子扣库存
     * @return 1=成功, 0=库存不足, -1=已抢购过
     */
    public int tryDecrStock(Long productId, Long userId, int quantity) {
        try {
            String stockKey = RedisKey.stock(productId);
            String doneKey = RedisKey.userSeckill(productId);

            List<String> keys = Arrays.asList(stockKey, doneKey);
            Long result = redis.execute(seckillScript, keys, 
                    String.valueOf(userId), String.valueOf(quantity));

            return result != null ? result.intValue() : 0;
        } catch (Exception e) {
            System.err.println("[LuaSeckill] 执行Lua脚本失败: " + e.getMessage());
            return -2; // 脚本执行失败
        }
    }

    /**
     * 回滚库存（取消订单时使用）
     */
    public void rollbackStock(Long productId, Long userId, int quantity) {
        try {
            String stockKey = RedisKey.stock(productId);
            String doneKey = RedisKey.userSeckill(productId);

            redis.opsForValue().increment(stockKey, quantity);
            redis.opsForSet().remove(doneKey, String.valueOf(userId));
        } catch (Exception e) {
            System.err.println("[LuaSeckill] 回滚库存失败: " + e.getMessage());
        }
    }
}
