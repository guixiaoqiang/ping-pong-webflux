package com.challenge.pong

import spock.lang.Specification

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class PongThrottleSpec extends Specification {

    private final MutableClock clock = new MutableClock(Instant.parse('2026-08-20T00:00:00Z'))
    private final PongThrottle throttle = new PongThrottle(clock)

    def 'accepts one request and rejects another request in the same second'() {
        expect:
        throttle.tryAcquire()
        !throttle.tryAcquire()
    }

    def 'accepts a new request when the epoch second changes'() {
        given:
        throttle.tryAcquire()
        clock.current = clock.current.plusSeconds(1)

        expect:
        throttle.tryAcquire()
    }

    private static final class MutableClock extends Clock {
        private Instant current

        MutableClock(Instant current) {
            this.current = current
        }

        @Override
        ZoneId getZone() {
            ZoneOffset.UTC
        }

        @Override
        Clock withZone(ZoneId zone) {
            this
        }

        @Override
        Instant instant() {
            current
        }
    }
}
