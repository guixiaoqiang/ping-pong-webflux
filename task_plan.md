# Ping-Pong WebFlux 挑战项目计划

## 目标

交付两个可运行的 Spring Boot WebFlux 可执行 JAR：实现 Pong 每秒最多处理 1 个请求、所有本机 Ping JVM 合计每秒最多向外发送 2 个请求、每实例独立日志、Spock 测试与不低于 80% 的 JaCoCo 覆盖率。

## 当前阶段

第 5 阶段：交付与中文文档。

## 阶段进度

### 第 1 阶段：需求与设计

- [x] 提取题目与验收要求。
- [x] 选择以 `FileLock` 为核心的跨 JVM 限流方案。
- [x] 编写设计说明。
- [x] 获取设计确认。
- **状态：** 已完成

### 第 2 阶段：实施计划

- [x] 明确目录结构、测试范围、构建配置和运行命令。
- **状态：** 已完成

### 第 3 阶段：测试先行实现

- [x] 在生产代码前编写并验证 Pong 的失败 Spock 测试。
- [x] 实现 Pong 固定窗口节流与 WebFlux 接口。
- [x] 在生产代码前编写并验证 Ping 文件锁、结果分类、启动行为的失败测试。
- [x] 实现 Ping 跨 JVM 限流、WebClient 调用、调度及实例日志。
- **状态：** 已完成

### 第 4 阶段：验证

- [x] 运行 `mvn clean verify`。
- [x] 生成两个 Spring Boot 可执行 JAR。
- [x] 验证 JaCoCo 两个模块均通过 80% 指令覆盖率门槛。
- [x] 启动三个 Ping JVM，获得 `RESPONDED`、`PONG_THROTTLED`、`RATE_LIMITED` 三种实例日志。
- **状态：** 已完成

### 第 5 阶段：交付

- [x] 完成中文 README 与面试讲解材料。
- [x] 完成中文任务计划与设计/实施计划文档。
- [x] 最终核对文档、构建与演示脚本；`mvn clean verify` 通过，12 个 Spock 测试通过，两个模块的 JaCoCo 80% 覆盖率门槛均已满足，多 JVM 演示已产生三类预期日志并完成进程清理。
- **状态：** 已完成

## 已做出的关键决策

| 决策 | 原因 |
|---|---|
| Maven 多模块工程 | 一个可复现的构建中独立打包 Ping 与 Pong。 |
| `FileLock` 加共享状态文件 | 不引入外部基础设施，也能满足单机多 JVM 的 2 RPS 约束。 |
| 固定 UTC 秒窗口 | 直接对应题目“given second”，可借助测试时钟稳定验证。 |
| 每实例键值对日志 | 可按实例快速检索题目规定的三个结果。 |
| Ping 使用 `server.port=0` | WebFlux 服务器提供非守护线程使独立 JVM 持续运行，又不会发生端口冲突。 |
| 演示脚本直接调用 `$env:JAVA_HOME\bin\java.exe` | 避开 Windows `javapath` 启动器，确保脚本拿到并能停止真实 JVM PID。 |

## 处理过的问题

| 问题 | 处理方式 |
|---|---|
| 目标目录没有 Git 仓库 | 作为独立面试交付目录处理，不创建无关 Git 元数据。 |
| Spock 的临时目录字段为 `null` | 使用 `spock.lang.TempDir`，而不是 JUnit 的 `@TempDir`。 |
| `mvn verify` 未执行 `*Spec` | 在 Surefire 中显式加入 `**/*Spec.*`。 |
| 初次演示中 Ping 连接失败 | 脚本改为等待 Pong 绑定端口；随后发现 Ping 的非 Web 上下文会让 JVM 退出，改为 WebFlux 随机端口。 |
| Windows PowerShell 5.1 不支持 `Select-Object -Reverse` | 改为 .NET `Array.Reverse`。 |
| 使用 `javapath` 启动器导致无法关闭真实 JVM | 使用 `JAVA_HOME\bin\java.exe`，直接管理真实 Java 进程。 |
