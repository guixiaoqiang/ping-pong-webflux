package com.challenge.ping.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 基于 SLF4J 的 Ping 事件日志记录器。
 * <p>
 * 每一条日志都附带实例标识、结果类型和详情，便于按 Ping 进程分别审查。
 */
public final class Slf4jPingEventLogger implements PingEventLogger {

    /** 当前类使用的 SLF4J 日志器。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(Slf4jPingEventLogger.class);

    /** 当前 Ping JVM 的可读实例标识。 */
    private final String instanceId;

    /**
     * 创建绑定特定 Ping 实例的日志记录器。
     *
     * @param instanceId 当前 Ping 实例标识
     */
    public Slf4jPingEventLogger(String instanceId) {
        this.instanceId = instanceId;
    }

    /**
     * 记录一次 Ping 处理结果。
     *
     * @param outcome 本次调用的最终结果
     * @param detail 补充信息，例如 HTTP 状态码或响应内容
     */
    @Override
    public void log(PingOutcome outcome, String detail) {
        LOGGER.info("INSTANCE={} EVENT={} DETAIL={}", instanceId, outcome, detail);
    }
}
