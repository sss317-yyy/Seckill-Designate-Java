package com.example.seckill.util;

import cn.hutool.core.lang.Snowflake;
import cn.hutool.core.util.IdUtil;
import org.springframework.stereotype.Component;

/**
 * 雪花算法生成唯一订单号，避免高并发下重复。
 */
@Component
public class SnowflakeIdGenerator {

    private final Snowflake snowflake = IdUtil.getSnowflake(1, 1);

    public long nextId() {
        return snowflake.nextId();
    }

    public String nextIdStr() {
        return String.valueOf(snowflake.nextId());
    }
}
