package com.example.seckill.constant;

/**
 * RabbitMQ 队列与交换机
 */
public final class QueueConstant {

    public static final String SECKILL_QUEUE = "seckill.order.queue";
    public static final String SECKILL_EXCHANGE = "seckill.exchange";
    public static final String SECKILL_ROUTING_KEY = "seckill.order";

    private QueueConstant() {}
}
