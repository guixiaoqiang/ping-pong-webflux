package com.challenge.ping.ratelimit;

/**
 * Ping 侧全局限流器对一次发送尝试作出的决定。
 */
public enum PermitDecision {
    /** 当前秒仍有全局发送额度，请求可以发送至 Pong。 */
    ALLOWED,

    /** 当前秒的全局发送额度已经耗尽，请求不能发送至 Pong。 */
    RATE_LIMITED
}
