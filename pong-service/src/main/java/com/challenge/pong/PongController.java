package com.challenge.pong;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Pong 服务的 WebFlux HTTP 接口。
 * <p>
 * 接受 Ping 的请求，并依据 {@link PongThrottle} 返回 World 或 HTTP 429。
 */
@RestController
@RequestMapping("/api")
public class PongController {

    /** 控制 Pong 在每个秒窗口中的可接受请求数量。 */
    private final PongThrottle throttle;

    /**
     * 创建 Pong 接口控制器。
     *
     * @param throttle Pong 的限流器
     */
    public PongController(PongThrottle throttle) {
        this.throttle = throttle;
    }

    /**
     * 处理 Ping 发出的问候请求。
     *
     * @return 获得许可时响应 HTTP 200 和 World；超出当前秒额度时响应 HTTP 429
     */
    @PostMapping(value = "/pong", produces = MediaType.TEXT_PLAIN_VALUE)
    public Mono<ResponseEntity<String>> pong() {
        if (throttle.tryAcquire()) {
            return Mono.just(ResponseEntity.ok("World"));
        }
        return Mono.just(ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build());
    }
}
