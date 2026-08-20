package com.challenge.ping.client;

import com.challenge.ping.ratelimit.PermitDecision;
import com.challenge.ping.ratelimit.RequestRateLimiter;
import java.net.URI;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * 执行一次完整 Ping 流程的应用服务。
 * <p>
 * 流程先申请跨 JVM 发送许可，再调用 Pong，最后将结果记录为可审查的事件日志。
 */
public final class PingAttemptService {

    /** 控制所有 Ping JVM 合计发送速率的限流器。 */
    private final RequestRateLimiter rateLimiter;

    /** 调用 Pong 接口的响应式 HTTP 客户端。 */
    private final WebClient webClient;

    /** 本次调用目标 Pong 接口的地址。 */
    private final URI pongUrl;

    /** 记录调用结果的事件日志器。 */
    private final PingEventLogger eventLogger;

    /**
     * 创建一次 Ping 调用服务。
     *
     * @param rateLimiter 跨 JVM 限流器
     * @param webClient 响应式 HTTP 客户端
     * @param pongUrl Pong 接口地址
     * @param eventLogger 事件日志记录器
     */
    public PingAttemptService(RequestRateLimiter rateLimiter, WebClient webClient, URI pongUrl,
            PingEventLogger eventLogger) {
        this.rateLimiter = rateLimiter;
        this.webClient = webClient;
        this.pongUrl = pongUrl;
        this.eventLogger = eventLogger;
    }

    /**
     * 异步执行一次 Ping 调用。
     * <p>
     * 文件锁是阻塞操作，因此限流判断在 {@code boundedElastic} 调度器执行；
     * HTTP 调用继续使用 WebClient 的响应式链路。
     *
     * @return 包含本次调用最终结果的 Mono
     */
    public Mono<PingOutcome> attempt() {
        return Mono.fromCallable(rateLimiter::tryAcquire)
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(decision -> decision == PermitDecision.RATE_LIMITED
                        ? record(PingOutcome.RATE_LIMITED, "REQUEST_NOT_SENT")
                        : callPong())
                .onErrorResume(exception -> record(PingOutcome.ERROR, errorDetail(exception)));
    }

    /**
     * 向 Pong 发送 HTTP POST 请求，并将响应映射为业务结果。
     *
     * @return 包含 Pong 调用结果的 Mono
     */
    private Mono<PingOutcome> callPong() {
        return webClient.post()
                .uri(pongUrl)
                .exchangeToMono(response -> {
                    if (response.statusCode().is2xxSuccessful()) {
                        return response.bodyToMono(String.class)
                                .defaultIfEmpty("")
                                .flatMap(body -> record(PingOutcome.RESPONDED, "BODY=" + body));
                    }
                    if (response.statusCode().value() == 429) {
                        return response.releaseBody()
                                .then(record(PingOutcome.PONG_THROTTLED, "HTTP_STATUS=429"));
                    }
                    return response.releaseBody()
                            .then(record(PingOutcome.ERROR,
                                    "HTTP_STATUS=" + response.statusCode().value()));
                })
                .onErrorResume(exception -> record(PingOutcome.ERROR, errorDetail(exception)));
    }

    /**
     * 记录结果并将同一结果包装为响应式返回值。
     *
     * @param outcome 本次调用的最终结果
     * @param detail 结果详情
     * @return 包含该结果的 Mono
     */
    private Mono<PingOutcome> record(PingOutcome outcome, String detail) {
        eventLogger.log(outcome, detail);
        return Mono.just(outcome);
    }

    /**
     * 将异常转换为适合写入日志的简短描述。
     *
     * @param exception 原始异常
     * @return 异常类型与消息；没有消息时只返回异常类型
     */
    private String errorDetail(Throwable exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            return exception.getClass().getSimpleName();
        }
        return exception.getClass().getSimpleName() + ":" + message;
    }
}
