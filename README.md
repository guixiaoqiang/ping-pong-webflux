# Ping-Pong Spring WebFlux 面试挑战项目

## 项目内容

这是一个 Maven 多模块项目，包含两个可独立运行的 Spring Boot WebFlux 服务：

| 模块 | 可执行文件 | 职责 |
|---|---|---|
| `pong-service` | `pong-service-1.0.0.jar` | 提供 `POST /api/pong`。在同一个 UTC 秒窗口内只接受 1 个请求；后续请求返回 HTTP `429`。 |
| `ping-service` | `ping-service-1.0.0.jar` | 每秒尝试调用一次 Pong。所有本机 Ping JVM 通过共享状态文件和 `FileLock` 协作，全局最多向 Pong 发出 2 个请求/秒。 |

项目刻意不引入 Redis、数据库或消息队列。题目限定所有进程运行在一台机器上，因此 `FileChannel.lock()` 足以完成跨 JVM 协调。若扩展为多台机器部署，应使用 Redis、API Gateway 或其他分布式限流组件替代文件锁。

## 环境要求

- JDK 17
- Maven 3.6.3 或以上
- PowerShell 5.1 或 PowerShell 7+
- 已配置 `JAVA_HOME`，并且 `$env:JAVA_HOME\bin\java.exe` 存在

## 编译与测试

在项目根目录执行：

```powershell
mvn clean verify
```

该命令会执行 Groovy/Spock 测试、生成两个可执行 JAR、输出 JaCoCo 覆盖率报告，并在任一模块的指令覆盖率低于 `80%` 时使构建失败。

覆盖率报告路径：

- `pong-service/target/site/jacoco/index.html`
- `ping-service/target/site/jacoco/index.html`

## 手工启动服务

先在一个终端启动 Pong：

```powershell
java -jar .\pong-service\target\pong-service-1.0.0.jar
```

随后在三个独立终端启动 Ping。三个进程必须使用同一个绝对状态文件路径、不同的实例 ID：

```powershell
$stateFile = Join-Path $PWD 'runtime\ping-rate-limit.state'
java -jar .\ping-service\target\ping-service-1.0.0.jar --ping.instance-id=ping-1 --ping.rate-limit-file=$stateFile
java -jar .\ping-service\target\ping-service-1.0.0.jar --ping.instance-id=ping-2 --ping.rate-limit-file=$stateFile
java -jar .\ping-service\target\ping-service-1.0.0.jar --ping.instance-id=ping-3 --ping.rate-limit-file=$stateFile
```

Ping 会在 `server.port=0` 上启动 WebFlux 服务端，因此每个 JVM 会获得不同的临时端口，能够保持进程存活且不会发生端口冲突。它没有对外业务接口。Pong 固定监听 `8081` 端口。

## 一键多 JVM 演示

先完成构建，再执行：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\demo.ps1
```

脚本会等待 Pong 真正绑定 `8081` 后启动三个 Ping JVM，默认观察 12 秒。它只会删除项目内的 `runtime/ping-rate-limit.state` 与 `logs/`，只会停止它自己启动的真实 JDK Java 进程，并打印进程 PID。

查看每个实例的日志：

```powershell
Get-Content .\logs\ping-*.log
```

日志结果含义：

| 日志事件 | 含义 |
|---|---|
| `EVENT=RESPONDED DETAIL=BODY=World` | Ping 已发出请求，Pong 成功返回 `World`。 |
| `EVENT=PONG_THROTTLED DETAIL=HTTP_STATUS=429` | Ping 已发出请求，但 Pong 在该秒内已经接受过一个请求。 |
| `EVENT=RATE_LIMITED DETAIL=REQUEST_NOT_SENT` | Ping 没有拿到跨 JVM 的 2 RPS 许可，因此未发送 HTTP 请求。 |
| `EVENT=ERROR` | 本地文件操作或 HTTP 调用失败；下一次调度不会受影响。 |

在同一 UTC 秒窗口内，两个 Ping 实例会取得许可并请求 Pong；Pong 接受其中一个并对另一个返回 `429`。其余 Ping 实例会记录 `RATE_LIMITED`，不会调用 Pong。具体由哪个实例获得许可受操作系统调度影响，但全局许可数量不会超过 2。

日志是在 HTTP 响应完成后写入，因此日志的墙钟时间可能跨越秒窗口边界。限流窗口本身由 `FileWindowRateLimiterSpec` 的可控 `Clock` 验证，不依赖网络时延或日志时间戳。

## 核心设计

### Pong：固定秒窗口限流

`PongThrottle` 在一个同步方法中保存 `(epochSecond, acceptedCount)`。当前 UTC 秒变化时重置计数；当前秒的第一个请求返回许可，后续请求被拒绝。`PongController` 将结果映射为 WebFlux 的 `200 World` 或 `429 Too Many Requests`。

### Ping：跨进程 2 RPS 限流

每个 Ping 进程打开同一个配置的状态文件，获取排他 `FileLock`，读取 UTF-8 文本状态 `epochSecond,count`。若当前秒少于两个许可，就在锁内持久化递增后的计数；否则直接拒绝。HTTP `WebClient` 调用发生在释放锁之后，因此慢网络不会阻塞其他 JVM 的限流决策。

文件锁是阻塞 I/O，所以限流器运行在 Reactor 的 `boundedElastic` 调度器；HTTP 客户端仍是响应式 WebFlux 调用。

## 测试策略

| Spock 规格 | 覆盖行为 |
|---|---|
| `PongThrottleSpec` | 当前秒首个请求通过、第二个请求拒绝、进入下一秒后重置。 |
| `PongControllerSpec` | WebFlux 控制器精确返回 `200/World`，随后返回 `429`。 |
| `FileWindowRateLimiterSpec` | 两个实例共享许可、下一秒重置、损坏状态文件恢复。 |
| `PingAttemptServiceSpec` | `World`、Pong `429`、本地拒绝、HTTP 失败和本地限流器失败的分类与日志。 |
| `PingApplicationSpec` | Ping 启动随机端口的响应式服务端，确保独立 JVM 持续运行且实例间无端口冲突。 |

所有固定窗口测试使用可变 `Clock`，不使用 `sleep`。Ping 客户端测试注入 `WebClient` 的交换函数，因此可以稳定测试 HTTP 状态映射，无需依赖真实网络。

## 面试讲解建议

1. 先讲职责边界：Pong 管理“服务本身每秒只处理一次”；Ping 管理“所有 Ping JVM 每秒最多对外发送两次”。
2. 说明为什么不能用 Ping 进程内计数器：每个 JVM 都有自己的内存，无法相互约束。`FileLock` 提供同一台机器上跨 JVM 的临界区。
3. 说明为什么“状态更新”必须在锁内，而“HTTP 调用”必须在锁外：许可发放需要原子性，网络耗时不能占用锁。
4. 说明固定 UTC 秒窗口的取舍：它严格对应题目“given second”的表述；生产环境若需要平滑突发，应换成 Redis/API Gateway 的令牌桶或滑动窗口。
5. 现场运行 `scripts/demo.ps1`，打开三个 `logs/ping-*.log`，展示 `RESPONDED`、`PONG_THROTTLED`、`RATE_LIMITED` 三类结果。

## 边界与限制

`FileLock` 仅适用于所有 Ping 进程共享同一本地文件系统的场景，不可用于跨主机或不可靠网络文件系统。项目也没有添加自动重试/退避，因为重试同样必须先经过共享限流器，否则会悄悄突破题目要求的出站 RPS。
