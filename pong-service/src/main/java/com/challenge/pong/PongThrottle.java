package com.challenge.pong;

import java.time.Clock;

/**
 * Pong 服务的固定秒窗口限流器。
 * <p>
 * 在任意一个 UTC 秒内只允许一个请求获得许可。方法使用同步锁保护，
 * 因此同一 Pong JVM 内的并发请求不会同时突破该限制。
 */
public final class PongThrottle {

    /** 提供当前 UTC 时间，测试时可替换为可控时钟。 */
    private final Clock clock;

    /** 当前限流窗口对应的 Unix 时间戳秒。 */
    private long windowSecond = Long.MIN_VALUE;

    /** 当前秒窗口内已经接受的请求数量。 */
    private int acceptedInWindow;

    /**
     * 创建 Pong 的秒窗口限流器。
     *
     * @param clock 当前时间来源
     */
    public PongThrottle(Clock clock) {
        this.clock = clock;
    }

    /**
     * 尝试取得当前秒窗口内唯一的一次请求许可。
     *
     * @return 已取得许可时返回 {@code true}，当前秒已达到上限时返回 {@code false}
     */
    public synchronized boolean tryAcquire() {
        // 秒窗口切换后，重新开始统计本秒的已接受请求数。
        long currentSecond = clock.instant().getEpochSecond();
        if (currentSecond != windowSecond) {
            windowSecond = currentSecond;
            acceptedInWindow = 0;
        }

        if (acceptedInWindow >= 1) {
            return false;
        }

        acceptedInWindow++;
        return true;
    }
}
