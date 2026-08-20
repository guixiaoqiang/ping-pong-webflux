# Progress Log

## 2026-08-20

### Phase 1: Requirements and Design
- **Status:** complete
- Captured the complete challenge requirements.
- Confirmed the Java and Maven toolchain.
- Created the target project directory.
- Wrote the FileLock-based design specification.
- Received user approval for the design.

### Phase 2: Implementation Plan
- **Status:** complete
- Wrote the test-first implementation plan with source layout, focused test commands, build configuration, and demonstration procedure.
- Checked the selected Spring Boot line against its official system requirements: the installed Java 17 and Maven 3.9.14 are compatible.

### Phase 3: Test-First Implementation
- **Status:** in_progress
- Next action: create the Maven test harness and write failing Pong specifications before any production source code.
- Maven modules resolve and run with the configured Groovy/Spock test toolchain.
- Pong fixed-window and controller specifications pass after red-green implementation.
- File-rate-limit specification initially failed before production behavior because JUnit `@TempDir` is not injected by Spock; root cause confirmed from official Spock documentation and corrected to `spock.lang.TempDir`.
- Ping response specification had a compile-time test-scaffolding error because a Spock Stub was created in a static helper; corrected by making that helper an instance method.
- First `mvn clean verify` packaged both JARs but revealed Surefire did not discover `*Spec` classes in its default lifecycle. Explicit targeted execution proved the specs pass; the module POMs now include `**/*Spec.*` so normal verification executes them and produces JaCoCo data.
- Full `mvn clean verify` then ran 3 Pong and 8 Ping Spock tests with zero failures, created both executable JARs, and passed both JaCoCo checks.
- First multi-JVM demo diagnosis: fixed eight-second script duration expired before Ping startup completed, causing Pong to be stopped before its first client requests. Script now waits for Pong port readiness and observes Ping for twelve seconds.
- Second demo revealed Windows PowerShell 5.1 lacks `Select-Object -Reverse`, leaving the first Pong process active; terminated only the verified project PID, confirmed port 8081 clear, and changed cleanup to `[Array]::Reverse()`.
- Standalone Ping diagnosis showed the execution environment terminates background Java children soon after startup; changed the scheduler to the approved immediate-first-tick behavior so an event is made as soon as Ping becomes ready rather than after a further one-second delay.
- Improved Ping `ERROR` events to include the exception message, and changed demo lifecycle cleanup to explicit script-started PIDs after a remaining Pong was observed with process-object cleanup.
- Root cause confirmed by a new failing `PingApplicationSpec`: `web-application-type=none` created an annotation context and the standalone JVM exited. Configuration now starts a reactive WebFlux server on port `0`, keeping every Ping JVM alive without port conflicts.
- Final end-to-end run produced all three required events. Cleared its four script-started JVMs and made demo lifecycle cleanup explicitly observable with exact PID output and wait-for-exit behavior.

### Phase 4: Final Verification and Delivery
- **Status:** complete
- Ran a fresh `mvn clean verify`: 3 Pong and 9 Ping Spock specifications passed, both executable JARs were rebuilt, and both JaCoCo 80% instruction coverage gates passed.
- Ran the 12-second multi-JVM demonstration: the per-instance logs contained `RESPONDED`, `PONG_THROTTLED`, and `RATE_LIMITED`; the post-run process check found no remaining project Java processes.
- Translated the README, task plan, design specification, and implementation plan into Chinese for interview delivery.

## Test Results
| Test | Result |
|---|---|
| Java toolchain (`java -version`) | Java 17.0.12 available |
| Maven toolchain (`mvn -version`) | Maven 3.9.14 available |
| Official Spring Boot 3.3 requirements | Java 17+, Maven 3.6.3+ | Installed Java 17/Maven 3.9.14 compatible |

## Error Log
| Error | Resolution |
|---|---|
| Target folder has no Git repository | Kept the solution self-contained and excluded commit steps. |
| Initial web result handling type error | Retrieved the official search result as text instead of iterating a string. |
| `@TempDir` remained null in a Spock spec | Used the JUnit annotation; corrected it to Spock's own `spock.lang.TempDir` extension. |
| Spock Stub declared in static helper | Spock forbids interactions in static scope; made the helper an instance method. |
| Normal Maven verification skipped `*Spec` classes | Configured Surefire includes for Spock specification names in both service modules. |
| First demo stopped Pong before Ping had started | Replaced fixed Pong startup delay with a port-readiness wait and increased the post-Ping observation window. |
| PowerShell 5.1 does not support `Select-Object -Reverse` | Use .NET array reversal for lifecycle cleanup. |
| Pong remained after process-object cleanup | Store and clean only `Start-Process` result PIDs in reverse start order. |
| Ping used a non-web context and stopped | Added a failing startup spec, then configured reactive WebFlux with an ephemeral port. |
| Demo cleanup was not visibly verifiable | Print exact started/stopped PIDs and wait for each process exit. |
