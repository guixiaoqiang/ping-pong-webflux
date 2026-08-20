package com.challenge.pong;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * Pong 服务的 Spring Boot 启动类和基础 Bean 配置。
 */
@SpringBootApplication
public class PongApplication {

    /**
     * 启动 Pong 服务。
     *
     * @param args Spring Boot 启动参数
     */
    public static void main(String[] args) {
        SpringApplication.run(PongApplication.class, args);
    }

    /**
     * 提供统一的 UTC 时钟，保证限流窗口与测试时钟的语义一致。
     *
     * @return 系统 UTC 时钟
     */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /**
     * 创建每秒最多接受一次请求的 Pong 限流器。
     *
     * @param clock 当前时间来源
     * @return Pong 秒窗口限流器
     */
    @Bean
    PongThrottle pongThrottle(Clock clock) {
        return new PongThrottle(clock);
    }
}
