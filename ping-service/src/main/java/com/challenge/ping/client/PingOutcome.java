package com.challenge.ping.client;

/**
 * 一次 Ping 调用流程的最终结果，用于实例日志和测试断言。
 */
public enum PingOutcome {
    /** 请求已发送，Pong 成功返回了业务响应。 */
    RESPONDED,

    /** Ping 侧全局配额不足，请求没有发送。 */
    RATE_LIMITED,

    /** 请求已经发送，但 Pong 因自身节流返回了 HTTP 429。 */
    PONG_THROTTLED,

    /** 文件操作或 HTTP 调用发生了未预期的错误。 */
    ERROR
}
