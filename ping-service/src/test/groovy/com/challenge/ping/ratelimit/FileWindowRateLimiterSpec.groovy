package com.challenge.ping.ratelimit

import spock.lang.Specification
import spock.lang.TempDir

import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class FileWindowRateLimiterSpec extends Specification {

    @TempDir
    Path tempDir

    def 'shares two permits between limiter instances in the same second'() {
        given:
        def clock = new MutableClock(Instant.parse('2026-08-20T00:00:00Z'))
        def stateFile = tempDir.resolve('shared-rate.state')
        def firstProcess = new FileWindowRateLimiter(stateFile, clock, 2)
        def secondProcess = new FileWindowRateLimiter(stateFile, clock, 2)

        expect:
        firstProcess.tryAcquire() == PermitDecision.ALLOWED
        secondProcess.tryAcquire() == PermitDecision.ALLOWED
        firstProcess.tryAcquire() == PermitDecision.RATE_LIMITED
    }

    def 'resets the permit count in the next epoch second'() {
        given:
        def clock = new MutableClock(Instant.parse('2026-08-20T00:00:00Z'))
        def limiter = new FileWindowRateLimiter(tempDir.resolve('rate.state'), clock, 2)
        limiter.tryAcquire()
        limiter.tryAcquire()

        when:
        clock.current = clock.current.plusSeconds(1)

        then:
        limiter.tryAcquire() == PermitDecision.ALLOWED
    }

    def 'recovers from malformed state content'() {
        given:
        def stateFile = tempDir.resolve('invalid.state')
        Files.writeString(stateFile, 'not,a,window')
        def limiter = new FileWindowRateLimiter(stateFile,
                new MutableClock(Instant.parse('2026-08-20T00:00:00Z')), 2)

        expect:
        limiter.tryAcquire() == PermitDecision.ALLOWED
        Files.readString(stateFile).trim().endsWith(',1')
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
