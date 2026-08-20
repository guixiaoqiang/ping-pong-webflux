# Ping-Pong WebFlux 设计说明

## 目标

构建两个可独立运行的 Spring Boot WebFlux 应用：Pong 在每个 UTC `epochSecond` 内最多接受 1 个请求并返回 `World`；多个 Ping JVM 通过本地共享文件锁协作，在同一秒内合计最多向 Pong 发出 2 个请求。

## 架构

项目采用 Maven Reactor，根 `pom.xml` 下有 `pong-service` 和 `ping-service` 两个模块。两个模块均使用 Java 17、Spring Boot 3.3.13、Spring WebFlux、Groovy/Spock 和 JaCoCo，并各自打包为 Spring Boot 可执行 JAR。

Pong 提供 `POST /api/pong`。`PongThrottle` 用同步方法保存当前 `(epochSecond, acceptedCount)`：新秒到来时重置计数，本秒第一个请求得到 `200 OK` 和 `World`，其余请求得到 `429 Too Many Requests`。

Ping 不提供业务 HTTP 接口，但以 `server.port=0` 启动响应式 WebFlux 服务端。随机端口使每个独立 JVM 具有非守护服务线程而持续运行，同时多个 Ping 不会产生端口冲突。Ping 启动后每秒调度一次（第一次立即执行）。每次外呼前，`FileWindowRateLimiter` 对共享状态文件加排他 `FileLock`，读写 `epochSecond,count`；当前秒少于 2 次时递增并发放许可，否则拒绝。文件锁在发起 HTTP 前释放。

Ping 用 `WebClient` 调用 Pong：

- `200`：记录 `EVENT=RESPONDED DETAIL=BODY=World`
- `429`：记录 `EVENT=PONG_THROTTLED DETAIL=HTTP_STATUS=429`
- 本地拒绝：记录 `EVENT=RATE_LIMITED DETAIL=REQUEST_NOT_SENT`
- 文件或 HTTP 异常：记录 `EVENT=ERROR`，不终止后续调度

## 配置接口

| 配置或接口 | 默认值/约定 |
|---|---|
| Pong 接口 | `POST http://localhost:8081/api/pong`，返回 `World` 或 `429`。 |
| `ping.pong-url` | `http://localhost:8081/api/pong`。 |
| `ping.instance-id` | 默认 `ping-<JVM进程号>`。 |
| `ping.rate-limit-file` | 系统临时目录下的 `ping-pong-rate-limit.state`。演示中的所有 Ping 必须配置为同一绝对路径。 |
| `ping.interval` | `PT1S`。 |
| `server.port` | Ping 为 `0`，Pong 为 `8081`。 |
| Ping 日志路径 | `logs/ping-${ping.instance-id}.log`。 |

## 并发和失败处理

- 以 UTC 秒作为窗口，精确对应题目“any given second”的定义。
- `FileLock` 在本机文件系统上序列化所有 JVM 对共享状态的读改写，第三个许可请求无法发送 HTTP。
- 空白、损坏或过长的状态文件在持锁时按当前秒、计数 0 恢复，保证本地演示可用性。
- 文件锁操作属于阻塞 I/O，Ping 在 Reactor `boundedElastic` 线程池上执行该步骤，不阻塞 WebFlux I/O 线程。
- HTTP 调用没有在文件锁内执行，网络慢不会让其他 JVM 无法申请许可。
- 固定窗口边界附近，响应完成日志的时间可能与许可时刻跨秒；限流正确性由带可控 `Clock` 的单元测试验证。

## 测试与覆盖率

所有规格放在 `src/test/groovy`：

| 规格 | 验证内容 |
|---|---|
| `PongThrottleSpec` | 同秒第一个通过、第二个拒绝、下一秒重置。 |
| `PongControllerSpec` | 控制器返回 `200/World` 和 `429`。 |
| `FileWindowRateLimiterSpec` | 跨两个限流器对象共享两个许可、窗口重置、损坏文件恢复。 |
| `PingAttemptServiceSpec` | 成功、Pong 节流、本地节流、HTTP 错误、文件限流错误的分类和日志。 |
| `PingApplicationSpec` | Ping 绑定随机 WebFlux 端口以保持独立 JVM 存活。 |

Surefire 显式包含 `**/*Spec.*`，确保 Maven 生命周期会执行 Spock 规格。JaCoCo 在每个服务模块上检查指令覆盖率，低于 `0.80` 时 `mvn verify` 失败；框架启动和配置类不计入该门槛。

## 本地演示

`scripts/demo.ps1` 使用 `$env:JAVA_HOME\bin\java.exe` 直接启动真实 JDK JVM，避免 Windows `javapath` 启动器的 PID 转发问题。脚本等待 Pong 端口就绪，再启动三个具有不同实例 ID、共享同一限流状态文件的 Ping JVM。脚本停止并等待它自己启动的 PID，日志保留在 `logs/` 中供检查。

