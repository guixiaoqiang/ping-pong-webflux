# Findings and Decisions

## Requirements
- Two standalone Spring Boot WebFlux JARs, Ping and Pong.
- Pong allows one handled request per second and returns HTTP 429 after that limit.
- All local Ping JVMs jointly allow only two outgoing requests per second using Java FileLock.
- Ping logs accepted responses, local rate-limit decisions, and Pong throttles independently per process.
- Spock/Groovy tests and Maven JaCoCo coverage of at least 80%.

## Environment
- Java 17.0.12 and Maven 3.9.14 are installed.
- `D:\java\ping-pong-webflux` was empty before this task.
- The workspace has no Git metadata.

## Research Findings
- Spring Boot 3.3.13 requires Java 17 or newer and Maven 3.6.3 or newer, so the installed Java 17/Maven 3.9.14 toolchain is compatible.
- Spring Boot's Maven parent supplies Java 17 compiler defaults and the Spring Boot repackage lifecycle integration.

## Issues Encountered
| Issue | Attempt | Resolution |
|---|---:|---|
| First web-search result was handled as an iterable object rather than a text result | 1 | Retrieved the result using a string serialization; the official Spring documentation was then available. |
| `@TempDir` test field was null in Spock | 1 | Official Spock documentation confirms that `spock.lang.TempDir`, not JUnit's annotation, activates the built-in injection extension. |
| Spock Stub was declared in a static helper | 1 | Moved the helper to instance scope because Spock interactions cannot be declared statically. |
| Normal Maven lifecycle skipped Spock specifications | 1 | Surefire defaults to `*Test` patterns; configured `**/*Spec.*` explicitly in both service modules. |
| First multi-JVM demo showed client connection failures | 1 | Pong was stopped after a fixed interval before Ping completed Spring Boot startup. Demo now waits for Pong port readiness and uses a twelve-second observation window. |
| Demo cleanup failed on Windows PowerShell 5.1 | 1 | `Select-Object -Reverse` is unavailable there; use `[Array]::Reverse()` on the explicitly started process list. |
| Ping integration processes are terminated shortly after launch by the execution environment | 1 | Corrected the scheduler to the approved immediate-first-tick design (`Duration.ZERO`); this produces the first real call as soon as application startup completes. |
| Pong still remained after reversing `Process` objects | 1 | Use an explicit list of PIDs returned by `Start-Process`; reverse and terminate those exact PIDs without relying on stale process handles. |
| Ping JVM stopped because it used a non-web application context | 1 | Spock startup specification proved it. Use a reactive WebFlux server on `server.port=0`; it keeps the JVM alive and avoids inter-instance port conflicts. |
| Demo script could leave started JVMs silently | 1 | Emit each started PID, use an explicit reversed array of only those PIDs, and wait for each stopped child process. |

## Design Reference
- `docs/superpowers/specs/2026-08-20-ping-pong-webflux-design.md`
