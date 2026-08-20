package com.challenge.pong

import org.springframework.http.HttpStatus
import spock.lang.Specification

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class PongControllerSpec extends Specification {

    def 'returns World for an accepted request and 429 for a further request in the same second'() {
        given:
        def controller = new PongController(new PongThrottle(new FixedClock()))

        when:
        def accepted = controller.pong().block()
        def throttled = controller.pong().block()

        then:
        accepted.statusCode == HttpStatus.OK
        accepted.body == 'World'
        throttled.statusCode == HttpStatus.TOO_MANY_REQUESTS
        throttled.body == null
    }

    private static final class FixedClock extends Clock {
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
            Instant.parse('2026-08-20T00:00:00Z')
        }
    }
}
