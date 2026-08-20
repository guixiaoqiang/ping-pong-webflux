# Ping-Pong WebFlux 实施计划与执行记录

**目标：** 完成两套可执行 Spring WebFlux 服务，满足 Pong 1 RPS、跨 JVM Ping 2 RPS、独立实例日志、Spock 测试和 JaCoCo 80% 门槛。

**技术栈：** Java 17、Spring Boot 3.3.13、Spring WebFlux、Maven、Groovy 4、Spock 2.3、JaCoCo 0.8.12、Logback。

## 最终目录职责

| 文件或目录 | 职责 |
|---|---|
| `pom.xml` | Maven Reactor、版本管理、JaCoCo 检查。 |
| `pong-service/` | Pong 启动类、固定窗口限流器、WebFlux 控制器和 Spock 测试。 |
| `ping-service/` | 文件锁限流器、WebClient 调用、日志、调度、WebFlux 生命周期和 Spock 测试。 |
| `scripts/demo.ps1` | 真实 JDK JVM 的多进程演示、端口就绪等待和精确 PID 清理。 |
| `README.md` | 中文运行指南、设计说明、面试讲解建议。 |

## 实施步骤

### 任务 1：建立构建与测试基座

- [x] 创建 Maven 父工程和 `pong-service`、`ping-service` 模块。
- [x] 配置 Spring Boot WebFlux、Groovy 4、Spock 2.3、GMavenPlus、Surefire。
- [x] 在 Surefire 中显式纳入 `**/*Spec.*`，保证 `mvn verify` 能发现 Groovy Spock 规格。
- [x] 配置 JaCoCo `prepare-agent`、`report`、`check`，每个模块要求至少 `0.80` 指令覆盖率。

### 任务 2：以测试先行实现 Pong

- [x] 先创建 `PongThrottleSpec`，确认因 `PongThrottle` 缺失而失败。
- [x] 实现同步固定秒窗口节流器，验证该规格通过。
- [x] 先创建 `PongControllerSpec`，确认控制器缺失时失败。
- [x] 实现 `POST /api/pong`，验证 `200/World` 与 `429` 映射。
- [x] 配置 Pong 固定监听端口 `8081` 并打包为可执行 JAR。

### 任务 3：以测试先行实现 Ping 跨 JVM 限流

- [x] 先创建 `FileWindowRateLimiterSpec`，确认实现缺失时失败。
- [x] 实现 `FileChannel.lock()` 排他锁、`epochSecond,count` 持久化、两许可上限和损坏文件恢复。
- [x] 用两个限流器对象共享一个临时状态文件，验证跨对象的两个许可限制。
- [x] 在 Reactor `boundedElastic` 调度器上执行文件锁，避免阻塞 WebFlux 线程。

### 任务 4：以测试先行实现 Ping 结果分类

- [x] 先创建 `PingAttemptServiceSpec`，覆盖成功、Pong 429、本地拒绝和异常路径。
- [x] 使用注入的 `WebClient` 交换函数测试状态映射，不依赖真实 HTTP 服务。
- [x] 实现 `RESPONDED`、`PONG_THROTTLED`、`RATE_LIMITED`、`ERROR` 的日志分类。
- [x] 保证限流器或 HTTP 异常只记录 `ERROR`，不会结束后续调度。

### 任务 5：实现运行时与实例日志

- [x] 装配 `PingProperties`、`PingConfiguration`、`PingScheduler` 和 `PingApplication`。
- [x] Ping 就绪后立即执行第一次请求，然后每秒串行调用一次。
- [x] 为每个 Ping 配置 `logs/ping-<instance>.log`，同时保留控制台输出。
- [x] 增加 `PingApplicationSpec` 并将 Ping 配置为 `server.port=0`，防止非 Web 上下文让独立 JVM 退出。

### 任务 6：文档、构建和真实演示

- [x] 编写中文 README、设计说明和实施计划。
- [x] 创建安全的 PowerShell 演示脚本：仅清理项目内文件，只停止自身启动的真实 JVM PID。
- [x] 验证三个 Ping 实例产生 `RESPONDED`、`PONG_THROTTLED` 和 `RATE_LIMITED` 日志。
- [x] 运行 `mvn clean verify`，确认 12 个 Spock 测试通过且两个模块的 JaCoCo 门槛通过。

## 验证命令

```powershell
mvn clean verify
powershell -ExecutionPolicy Bypass -File .\scripts\demo.ps1
Get-Content .\logs\ping-*.log
```

## 已解决的工程问题

| 问题 | 根因 | 解决方式 |
|---|---|---|
| Spock 临时目录为空 | 使用了 JUnit 的 `@TempDir`。 | 改用 `spock.lang.TempDir`。 |
| 正常 Maven 生命周期未运行规格 | Surefire 默认只匹配 `*Test`。 | 显式加入 `**/*Spec.*`。 |
| Ping JVM 启动后退出 | `web-application-type=none` 没有非守护服务线程。 | 启动 WebFlux 服务端并设置 `server.port=0`。 |
| 演示脚本无法停止 JVM | Windows `javapath` 是启动器，PID 不是真实 JDK JVM。 | 使用 `JAVA_HOME\bin\java.exe` 启动并管理真实 PID。 |
