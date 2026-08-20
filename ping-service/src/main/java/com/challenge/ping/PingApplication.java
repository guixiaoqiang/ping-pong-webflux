package com.challenge.ping;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Ping 服务的 Spring Boot 启动入口。
 */
@SpringBootApplication
public class PingApplication {

    /**
     * 启动 Ping 服务。
     * <p>
     * 当未通过系统属性或环境变量指定实例标识时，使用当前进程号生成默认标识，
     * 以便多个 Ping JVM 的日志可以区分。
     *
     * @param args Spring Boot 启动参数
     */
    public static void main(String[] args) {
        if (System.getProperty("ping.instance-id") == null && System.getenv("PING_INSTANCE_ID") == null) {
            System.setProperty("ping.instance-id", "ping-" + ProcessHandle.current().pid());
        }
        SpringApplication.run(PingApplication.class, args);
    }
}
