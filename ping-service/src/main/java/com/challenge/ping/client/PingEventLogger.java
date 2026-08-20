package com.challenge.ping.client;

/**
 * 记录 Ping 单次调用结果的抽象接口。
 * <p>
 * 使用接口可让业务逻辑不依赖具体日志框架，并方便在测试中替换记录实现。
 */
public interface PingEventLogger {

    /**
     * 记录一次 Ping 事件。
     *
     * @param outcome 本次调用的最终结果
     * @param detail 可供审查的结果详情
     */
    void log(PingOutcome outcome, String detail);
}
