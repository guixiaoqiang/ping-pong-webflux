package com.challenge.ping.ratelimit;

/**
 * Ping 发送请求前使用的限流抽象。
 * <p>
 * 实现可以通过文件锁、Redis 或其他机制，在不同 Ping JVM 之间协调发送配额。
 */
public interface RequestRateLimiter {

    /**
     * 尝试取得一次向 Pong 发送请求的许可。
     *
     * @return 本次许可的决策结果
     */
    PermitDecision tryAcquire();
}
