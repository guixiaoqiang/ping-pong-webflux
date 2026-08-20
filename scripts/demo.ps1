param(
    [ValidateRange(3, 60)]
    [int]$DurationSeconds = 12
)

$ErrorActionPreference = 'Stop'

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$runtimeDirectory = Join-Path $projectRoot 'runtime'
$logsDirectory = Join-Path $projectRoot 'logs'
$stateFile = Join-Path $runtimeDirectory 'ping-rate-limit.state'
$pongJar = Join-Path $projectRoot 'pong-service\target\pong-service-1.0.0.jar'
$pingJar = Join-Path $projectRoot 'ping-service\target\ping-service-1.0.0.jar'
if ([string]::IsNullOrWhiteSpace($env:JAVA_HOME)) {
    throw 'JAVA_HOME is required so the script can start and stop the actual java.exe process.'
}
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'
if (-not (Test-Path -LiteralPath $java -PathType Leaf)) {
    throw "JAVA_HOME does not contain bin\\java.exe: $env:JAVA_HOME"
}

foreach ($artifact in @($pongJar, $pingJar)) {
    if (-not (Test-Path -LiteralPath $artifact -PathType Leaf)) {
        throw "Missing $artifact. Run 'mvn clean package' from $projectRoot first."
    }
}

New-Item -ItemType Directory -Force -Path $runtimeDirectory | Out-Null
$projectPrefix = $projectRoot + [IO.Path]::DirectorySeparatorChar
foreach ($path in @($runtimeDirectory, $logsDirectory)) {
    $resolved = [IO.Path]::GetFullPath($path)
    if (-not $resolved.StartsWith($projectPrefix, [StringComparison]::OrdinalIgnoreCase)) {
        throw "Refusing to modify a path outside the project: $resolved"
    }
}

if (Test-Path -LiteralPath $stateFile) {
    Remove-Item -LiteralPath $stateFile -Force
}
if (Test-Path -LiteralPath $logsDirectory) {
    Remove-Item -LiteralPath $logsDirectory -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $logsDirectory | Out-Null

$startedProcessIds = [System.Collections.Generic.List[int]]::new()

function Wait-ForPongPort {
    param([int]$TimeoutSeconds = 30)

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if (Test-NetConnection -ComputerName '127.0.0.1' -Port 8081 -InformationLevel Quiet -WarningAction SilentlyContinue) {
            return
        }
        Start-Sleep -Milliseconds 250
    }
    throw "Pong did not start on port 8081 within $TimeoutSeconds seconds. See runtime\\pong.out.log."
}

try {
    $pong = Start-Process -FilePath $java -ArgumentList @('-jar', $pongJar) `
        -WorkingDirectory $projectRoot -RedirectStandardOutput (Join-Path $runtimeDirectory 'pong.out.log') `
        -RedirectStandardError (Join-Path $runtimeDirectory 'pong.err.log') -WindowStyle Hidden -PassThru
    [void]$startedProcessIds.Add($pong.Id)
    Write-Output "Started Pong PID=$($pong.Id)"

    Wait-ForPongPort

    foreach ($instanceId in @('ping-1', 'ping-2', 'ping-3')) {
        $ping = Start-Process -FilePath $java -ArgumentList @('-jar', $pingJar,
            "--ping.instance-id=$instanceId", "--ping.rate-limit-file=$stateFile") `
            -WorkingDirectory $projectRoot `
            -RedirectStandardOutput (Join-Path $runtimeDirectory "$instanceId.out.log") `
            -RedirectStandardError (Join-Path $runtimeDirectory "$instanceId.err.log") -WindowStyle Hidden -PassThru
        [void]$startedProcessIds.Add($ping.Id)
        Write-Output "Started Ping instance=$instanceId PID=$($ping.Id)"
    }

    Start-Sleep -Seconds $DurationSeconds
}
finally {
    $processIdsInReverseStartOrder = $startedProcessIds.ToArray()
    [Array]::Reverse($processIdsInReverseStartOrder)
    foreach ($startedProcessId in $processIdsInReverseStartOrder) {
        $process = Get-Process -Id $startedProcessId -ErrorAction SilentlyContinue
        if ($null -ne $process) {
            Write-Output "Stopping PID=$startedProcessId"
            Stop-Process -Id $startedProcessId -Force
            Wait-Process -Id $startedProcessId -Timeout 5 -ErrorAction SilentlyContinue
        }
    }
}

Start-Sleep -Milliseconds 300
Get-ChildItem -Path $logsDirectory -Filter 'ping-*.log' | Select-Object FullName, Length
