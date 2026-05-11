package com.example.seckill.config;

import com.example.seckill.constant.QueueConstant;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 秒杀订单异步队列：生产者发送秒杀请求，消费者消费并写库、扣 MySQL 库存。
 */
@Configuration
public class RabbitMQConfig {

    @Bean
    public Queue seckillOrderQueue() {
        return new Queue(QueueConstant.SECKILL_QUEUE, true);
    }

    @Bean
    public DirectExchange seckillExchange() {
        return new DirectExchange(QueueConstant.SECKILL_EXCHANGE, true, false);
    }

    @Bean
    public Binding seckillBinding() {
        return BindingBuilder.bind(seckillOrderQueue()).to(seckillExchange()).with(QueueConstant.SECKILL_ROUTING_KEY);
    }
}
