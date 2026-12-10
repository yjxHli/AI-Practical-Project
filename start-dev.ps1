<#
.SYNOPSIS
    人才智库系统开发环境一键启动（Windows PowerShell）。

.DESCRIPTION
    统一注入数据库口令、Nacos 服务发现与 RocketMQ 地址后，分别启动
    gateway/user/ai/data/curriculum 五个后端服务与前端 Vite 开发服务器。
    重点固定 NACOS_DISCOVERY_ENABLED=true：缺失时 data-service 通过 Feign
    调用 curriculum-service 会报“依赖服务暂不可用（503）”。

.PARAMETER DbPassword
    本机 MySQL root 口令；未传参时读取环境变量 MYSQL_ROOT_PASSWORD，均未提供则启动失败。

.PARAMETER SkipFrontend
    只启动后端，不启动前端。

.PARAMETER SkipChecks
    跳过中间件端口检查（MySQL/Redis/RocketMQ/Nacos）。

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File .\start-dev.ps1

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File .\start-dev.ps1 -SkipFrontend
#>
param(
    [string]$DbPassword = $env:MYSQL_ROOT_PASSWORD,
    [switch]$SkipFrontend,
    [switch]$SkipChecks
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$backend = Join-Path $root 'backend'
$frontend = Join-Path $root 'frontend'

if ([string]::IsNullOrWhiteSpace($DbPassword)) {
    throw '数据库口令未提供：请通过 -DbPassword 参数或环境变量 MYSQL_ROOT_PASSWORD 指定。'
}

# 本地开发密钥：首次生成后写入 .dev-secrets.env（已被 .gitignore 忽略）并复用，
# 避免每次重启更换密钥导致已加密的模型 API Key 无法解密。
$secretsFile = Join-Path $root '.dev-secrets.env'
$devSecrets = @{}
if (Test-Path $secretsFile) {
    Get-Content $secretsFile | ForEach-Object {
        if ($_ -match '^([A-Z_]+)=(.*)$') {
            $devSecrets[$Matches[1]] = $Matches[2]
        }
    }
}
function New-DevSecret {
    $bytes = New-Object byte[] 48
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $rng.GetBytes($bytes)
    } finally {
        $rng.Dispose()
    }
    return [Convert]::ToBase64String($bytes)
}
if ([string]::IsNullOrWhiteSpace($devSecrets['JWT_SECRET'])) {
    $devSecrets['JWT_SECRET'] = New-DevSecret
}
if ([string]::IsNullOrWhiteSpace($devSecrets['MODEL_KEY_SECRET'])) {
    $devSecrets['MODEL_KEY_SECRET'] = New-DevSecret
}
@('JWT_SECRET', 'MODEL_KEY_SECRET') | ForEach-Object {
    "$_=$($devSecrets[$_])"
} | Set-Content -Path $secretsFile -Encoding UTF8

if ([string]::IsNullOrWhiteSpace($env:JWT_SECRET)) {
    $env:JWT_SECRET = $devSecrets['JWT_SECRET']
}
if ([string]::IsNullOrWhiteSpace($env:MODEL_KEY_SECRET)) {
    $env:MODEL_KEY_SECRET = $devSecrets['MODEL_KEY_SECRET']
}

# 与各服务 application.yml 的占位符保持一致：手工重启时最容易漏掉的是 Nacos 开关。
$env:NACOS_SERVER_ADDR = 'localhost:8848'
$env:NACOS_DISCOVERY_ENABLED = 'true'
$env:ROCKETMQ_NAME_SERVER = 'localhost:9876'
$env:XXL_JOB_ADMIN_ADDRESSES = 'http://localhost:8090/xxl-job-admin'
# 本地开发兜底令牌；生产环境必须通过环境变量注入强随机令牌
if ([string]::IsNullOrWhiteSpace($env:XXL_JOB_ACCESS_TOKEN)) {
    $env:XXL_JOB_ACCESS_TOKEN = 'default_token'
}
$env:DATA_DB_PASSWORD = $DbPassword
$env:AI_DB_PASSWORD = $DbPassword
$env:CURRICULUM_DB_PASSWORD = $DbPassword
$env:USER_DB_PASSWORD = $DbPassword

function Write-Step {
    param([string]$Text)
    Write-Host "[dev] $Text" -ForegroundColor Cyan
}

function Write-Warn {
    param([string]$Text)
    Write-Host "[dev] $Text" -ForegroundColor Yellow
}

function Write-Fail {
    param([string]$Text)
    Write-Host "[dev] $Text" -ForegroundColor Red
}

# 快速端口探测：500ms 超时，避免 Test-NetConnection 在等待循环中过慢。
function Test-Port {
    param([int]$Port)
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect('127.0.0.1', $Port, $null, $null)
        if (-not $async.AsyncWaitHandle.WaitOne(500)) {
            return $false
        }
        $client.EndConnect($async)
        return $true
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Wait-Port {
    param(
        [int]$Port,
        [int]$TimeoutSeconds
    )
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if (Test-Port -Port $Port) {
            return $true
        }
        Start-Sleep -Seconds 2
    }
    return $false
}

if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    Write-Fail '未找到 mvn，请先安装 Maven 并加入 PATH。'
    exit 1
}
if (-not $SkipFrontend -and -not (Get-Command npm -ErrorAction SilentlyContinue)) {
    Write-Fail '未找到 npm，请先安装 Node.js 并加入 PATH（或使用 -SkipFrontend）。'
    exit 1
}

if (-not $SkipChecks) {
    $middlewares = @(
        [pscustomobject]@{ Name = 'MySQL'; Port = 3306 },
        [pscustomobject]@{ Name = 'Redis'; Port = 6379 },
        [pscustomobject]@{ Name = 'RocketMQ Namesrv'; Port = 9876 },
        [pscustomobject]@{ Name = 'Nacos'; Port = 8848 },
        [pscustomobject]@{ Name = 'XXL-Job Admin'; Port = 8090 }
    )
    $missing = @()
    foreach ($item in $middlewares) {
        if (-not (Test-Port -Port $item.Port)) {
            $missing += "$($item.Name)($($item.Port))"
        }
    }
    if ($missing.Count -gt 0) {
        Write-Fail ('中间件未就绪：' + ($missing -join '、'))
        Write-Warn '请先启动 Redis/RocketMQ/Nacos/XXL-Job：docker compose -f deploy/docker-compose.yml up -d redis rocketmq-namesrv rocketmq-broker nacos xxl-job-admin'
        Write-Warn 'MySQL 为本机服务，请确认已启动；如端口/口令不同，请用 -DbPassword 或 -SkipChecks。'
        exit 1
    }
    Write-Step '中间件端口检查通过'
}

$services = @(
    [pscustomobject]@{ Name = 'gateway-service'; Module = 'gateway-service'; Port = 8080 },
    [pscustomobject]@{ Name = 'user-service'; Module = 'user-service'; Port = 8081 },
    [pscustomobject]@{ Name = 'ai-service'; Module = 'ai-service'; Port = 8082 },
    [pscustomobject]@{ Name = 'data-service'; Module = 'data-service'; Port = 8083 },
    [pscustomobject]@{ Name = 'curriculum-service'; Module = 'curriculum-service'; Port = 8084 }
)

# 首次运行或清理过本地仓库时，先安装 common 依赖，否则 spring-boot:run 解析不到。
$commonJar = Join-Path $env:USERPROFILE '.m2\repository\com\xjy\common\1.0.0-SNAPSHOT\common-1.0.0-SNAPSHOT.jar'
if (-not (Test-Path $commonJar)) {
    Write-Step '首次运行：安装 common 模块到本地仓库...'
    Push-Location $backend
    try {
        mvn -q -pl common install -DskipTests
        if ($LASTEXITCODE -ne 0) {
            throw 'common 模块安装失败'
        }
    } finally {
        Pop-Location
    }
}

foreach ($service in $services) {
    if (Test-Port -Port $service.Port) {
        Write-Step "$($service.Name) 已在 $($service.Port) 运行，跳过启动"
        continue
    }
    $commandLine = "-NoExit -Command `"mvn -pl $($service.Module) spring-boot:run`""
    Start-Process -FilePath 'powershell.exe' -WorkingDirectory $backend `
        -ArgumentList $commandLine -WindowStyle Normal | Out-Null
    Write-Step "启动 $($service.Name)（端口 $($service.Port)），日志见新窗口"
}

$failed = @()
foreach ($service in $services) {
    Write-Step "等待 $($service.Name) 端口 $($service.Port) ..."
    if (-not (Wait-Port -Port $service.Port -TimeoutSeconds 180)) {
        $failed += $service.Name
    }
}

if ($failed.Count -gt 0) {
    Write-Fail ('服务启动超时：' + ($failed -join '、'))
    Write-Warn '请查看对应 PowerShell 窗口的首个 ERROR（常见原因：数据库口令、Nacos/RocketMQ 未就绪、端口占用）。'
    exit 1
}

if (-not $SkipFrontend) {
    if (-not (Test-Port -Port 5173)) {
        $frontendCommand = '-NoExit -Command "npm run dev"'
        Start-Process -FilePath 'powershell.exe' -WorkingDirectory $frontend `
            -ArgumentList $frontendCommand -WindowStyle Normal | Out-Null
        Write-Step '启动前端 Vite 开发服务器（端口 5173）'
    } else {
        Write-Step '前端 5173 已在运行，跳过启动'
    }
    if (-not (Wait-Port -Port 5173 -TimeoutSeconds 120)) {
        Write-Fail '前端启动超时，请查看前端 PowerShell 窗口。'
        exit 1
    }
}

Write-Host ''
Write-Step '开发环境已就绪'
Write-Host '  前端          http://localhost:5173'
Write-Host '  网关          http://localhost:8080'
Write-Host '  AI 服务       http://localhost:8082/actuator/health'
Write-Host '  数据服务      http://localhost:8083/actuator/health'
Write-Host '  课程服务      http://localhost:8084/actuator/health'
Write-Host '  Nacos 控制台  http://localhost:8848/nacos'
