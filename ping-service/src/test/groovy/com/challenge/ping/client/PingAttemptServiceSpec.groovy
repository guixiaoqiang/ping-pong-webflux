package com.challenge.ping.client

import com.challenge.ping.ratelimit.PermitDecision
import com.challenge.ping.ratelimit.RequestRateLimiter
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.ClientResponse
import org.springframework.web.reactive.function.client.ExchangeFunction
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import spock.lang.Specification

import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean

class PingAttemptServiceSpec extends Specification {

    def 'records the World response from Pong'() {
        given:
        def events = new RecordingPingEventLogger()
        def service = new PingAttemptService(allowedLimiter(), respondingClient(HttpStatus.OK, 'World'),
                URI.create('http://localhost:8081/api/pong'), events)

        expect:
        service.attempt().block() == PingOutcome.RESPONDED
        events.events == ['EVENT=RESPONDED DETAIL=BODY=World']
    }

    def 'records when Pong throttles an already-sent request'() {
        given:
        def events = new RecordingPingEventLogger()
        def service = new PingAttemptService(allowedLimiter(), respondingClient(HttpStatus.TOO_MANY_REQUESTS, ''),
                URI.create('http://localhost:8081/api/pong'), events)

        expect:
        service.attempt().block() == PingOutcome.PONG_THROTTLED
        events.events == ['EVENT=PONG_THROTTLED DETAIL=HTTP_STATUS=429']
    }

    def 'does not call Pong when the shared rate limit rejects the request'() {
        given:
        def wasCalled = new AtomicBoolean(false)
        def events = new RecordingPingEventLogger()
        def webClient = WebClient.builder().exchangeFunction({ request ->
            wasCalled.set(true)
            Mono.error(new IllegalStateException('Pong must not be called'))
        } as ExchangeFunction).build()
        def rateLimited = Stub(RequestRateLimiter) {
            tryAcquire() >> PermitDecision.RATE_LIMITED
        }
        def service = new PingAttemptService(rateLimited, webClient,
                URI.create('http://localhost:8081/api/pong'), events)

        expect:
        service.attempt().block() == PingOutcome.RATE_LIMITED
        !wasCalled.get()
        events.events == ['EVENT=RATE_LIMITED DETAIL=REQUEST_NOT_SENT']
    }

    def 'records a transport failure and keeps the scheduled stream alive'() {
        given:
        def events = new RecordingPingEventLogger()
        def webClient = WebClient.builder().exchangeFunction({ request ->
            Mono.error(new IllegalStateException('connection refused'))
        } as ExchangeFunction).build()
        def service = new PingAttemptService(allowedLimiter(), webClient,
                URI.create('http://localhost:8081/api/pong'), events)

        expect:
        service.attempt().block() == PingOutcome.ERROR
        events.events == ['EVENT=ERROR DETAIL=IllegalStateException:connection refused']
    }

    def 'records a local rate limiter failure without failing the scheduled stream'() {
        given:
        def events = new RecordingPingEventLogger()
        def failedLimiter = Stub(RequestRateLimiter) {
            tryAcquire() >> { throw new IllegalStateException('state file unavailable') }
        }
        def webClient = WebClient.builder().exchangeFunction({ request ->
            Mono.error(new IllegalStateException('Pong must not be called'))
        } as ExchangeFunction).build()
        def service = new PingAttemptService(failedLimiter, webClient,
                URI.create('http://localhost:8081/api/pong'), events)

        expect:
        service.attempt().block() == PingOutcome.ERROR
        events.events == ['EVENT=ERROR DETAIL=IllegalStateException:state file unavailable']
    }

    private RequestRateLimiter allowedLimiter() {
        Stub(RequestRateLimiter) {
            tryAcquire() >> PermitDecision.ALLOWED
        }
    }

    private static WebClient respondingClient(HttpStatus status, String body) {
        WebClient.builder().exchangeFunction({ request ->
            Mono.just(ClientResponse.create(status)
                    .header('Content-Type', MediaType.TEXT_PLAIN_VALUE)
                    .body(body)
                    .build())
        } as ExchangeFunction).build()
    }

    private static final class RecordingPingEventLogger implements PingEventLogger {
        final List<String> events = []

        @Override
        void log(PingOutcome outcome, String detail) {
            events << "EVENT=${outcome} DETAIL=${detail}"
        }
    }
}
