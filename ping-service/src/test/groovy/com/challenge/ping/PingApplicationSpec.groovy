package com.challenge.ping

import org.springframework.boot.SpringApplication
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.boot.web.reactive.context.ReactiveWebServerApplicationContext
import spock.lang.Specification
import spock.lang.TempDir

import java.nio.file.Path

class PingApplicationSpec extends Specification {

    @TempDir
    Path tempDir

    def 'starts a reactive server on an ephemeral port so the Ping JVM remains alive'() {
        given:
        ConfigurableApplicationContext context = null

        when:
        context = SpringApplication.run(PingApplication,
                "--ping.rate-limit-file=${tempDir.resolve('rate-limit.state')}",
                '--ping.pong-url=http://127.0.0.1:1',
                '--ping.interval=PT1H')

        then:
        context instanceof ReactiveWebServerApplicationContext
        ((ReactiveWebServerApplicationContext) context).webServer.port > 0

        cleanup:
        context?.close()
    }
}
