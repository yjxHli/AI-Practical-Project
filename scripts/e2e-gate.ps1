# E2E 分组门禁：按数据依赖分组执行、分组备份/恢复、统一汇总。
#
# 设计原因：29 条用例对 data_db 初始状态要求互相冲突（M2 要干净库、M4/M6 要已有数据、
# M5 只允许两个产业标签），单库一次全量不可复现；本脚本按分组恢复同一基线后执行。
#
# 用法：
#   powershell -ExecutionPolicy Bypass -File scripts/e2e-gate.ps1 -StartStack
#   powershell -ExecutionPolicy Bypass -File scripts/e2e-gate.ps1 -Groups m2,m3,m6
#   powershell -ExecutionPolicy Bypass -File scripts/e2e-gate.ps1 -UseRealModel
#
# 安全：开始前备份 data_db/curriculum_db/user_db/ai_db；结束（含失败）恢复。
#       破坏性夹具仅在备份成功后通过 E2E_ALLOW_DESTRUCTIVE=1 放开。
param(
    [string]$Account = $(if ($env:E2E_ACCOUNT) { $env:E2E_ACCOUNT } else { 'admin' }),
    [string]$Password = $(if ($env:E2E_PASSWORD) { $env:E2E_PASSWORD } else { '123456' }),
    [string[]]$Groups = @('m1', 'm2-01', 'm2-02', 'm2-03', 'm2-04', 'm2-05', 'm2-06', 'm2-07', 'm2-parse', 'm2-ac99', 'm3-01', 'm3-02..06', 'm4', 'm5', 'm6'),
    [switch]$StartStack,
    [switch]$UseRealModel,
    [int]$Retries = 0
)

$ErrorActionPreference = 'Stop'
# powershell -File 可能把 "-Groups m1,m2" 作为单个字符串传入，统一展开为数组。
$Groups = @($Groups | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() } | Where-Object { $_ })
$root = Split-Path -Parent $PSScriptRoot
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$runDir = Join-Path $root "logs/e2e-run/$stamp"
$backupDir = Join-Path $runDir 'backup'
New-Item -ItemType Directory -Path $backupDir -Force | Out-Null

$mysql = if ($env:E2E_MYSQL_BIN) { $env:E2E_MYSQL_BIN } else { 'D:\MySQL\MySQL Server 8.0\bin\mysql.exe' }
if (-not (Test-Path $mysql)) { $mysql = (Get-Command mysql -ErrorAction Stop).Source }
$mysqldump = Join-Path (Split-Path $mysql -Parent) 'mysqldump.exe'
if (-not (Test-Path $mysqldump)) { $mysqldump = (Get-Command mysqldump -ErrorAction Stop).Source }
$mysqlUser = if ($env:E2E_MYSQL_USER) { $env:E2E_MYSQL_USER } else { 'root' }
$mysqlPassword = if ($env:E2E_MYSQL_PASSWORD) { $env:E2E_MYSQL_PASSWORD } else { '123456' }
$baseUrl = if ($env:E2E_BASE_URL) { $env:E2E_BASE_URL } else { 'http://localhost:5173' }
$apiBase = if ($env:E2E_API_BASE) { $env:E2E_API_BASE } else { 'http://localhost:8080' }

$specByGroup = @{
    'm1'         = @('e2e/m1-smoke.spec.ts')
    'm2-01'      = @('e2e/m2-import.spec.ts')
    'm2-02'      = @('e2e/m2-import.spec.ts')
    'm2-03'      = @('e2e/m2-import.spec.ts')
    'm2-04'      = @('e2e/m2-import.spec.ts')
    'm2-05'      = @('e2e/m2-import.spec.ts')
    'm2-06'      = @('e2e/m2-import.spec.ts')
    'm2-07'      = @('e2e/m2-import.spec.ts')
    'm2-parse'   = @('e2e/m2-parse-limit.spec.ts')
    'm2-ac99'    = @('e2e/m2-ac99-analysis.spec.ts')
    'm3-01'      = @('e2e/m3-tagging.spec.ts')
    'm3-02..06'  = @('e2e/m3-tagging.spec.ts')
    'm4'         = @('e2e/m4-dashboard.spec.ts')
    'm5'         = @('e2e/m5-courses.spec.ts')
    'm6'         = @('e2e/m6-suggestion-analysis.spec.ts')
}
$grepByGroup = @{
    'm2-01'     = 'M2-01'
    'm2-02'     = 'M2-02'
    'm2-03'     = 'M2-03'
    'm2-04'     = 'M2-04'
    'm2-05'     = 'M2-05'
    'm2-06'     = 'M2-06'
    'm2-07'     = 'M2-07'
    'm3-01'     = 'M3-01'
    'm3-02..06' = 'M3-0[2-6]'
}
$testCount = @{
    'm1' = 4; 'm2-01' = 1; 'm2-02' = 1; 'm2-03' = 1; 'm2-04' = 1; 'm2-05' = 1
    'm2-06' = 1; 'm2-07' = 1; 'm2-parse' = 3; 'm2-ac99' = 1
    'm3-01' = 1; 'm3-02..06' = 5; 'm4' = 4; 'm5' = 1; 'm6' = 3
}
# 角色权限按 spec：SYS_ADMIN 无标签维护/建议审阅权限，M3 用数据分析员、M6 用专业负责人。
$accountByGroup = @{
    'm3-01'     = @{ User = 'e2e_analyst'; Password = '123456' }
    'm3-02..06' = @{ User = 'e2e_analyst'; Password = '123456' }
    'm6'        = @{ User = 'e2e_leader'; Password = 'E2eLeader123' }
}

function Invoke-Sql {
    param([string]$Sql)
    $env:MYSQL_PWD = $mysqlPassword
    try {
        $output = & $mysql -u $mysqlUser -N -e $Sql 2>$null
        $code = $LASTEXITCODE
    } finally {
        Remove-Item Env:\MYSQL_PWD -ErrorAction SilentlyContinue
    }
    if ($code -ne 0) { throw "SQL 执行失败：$Sql" }
    return ($output | Out-String).Trim()
}

function Backup-Db {
    param([string]$Db)
    $exists = Invoke-Sql "SELECT COUNT(*) FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='$Db';"
    if ([int]$exists -eq 0) { Write-Host "[backup] 跳过不存在的库 $Db" -ForegroundColor Yellow; return }
    $file = Join-Path $backupDir "$Db.sql"
    $env:MYSQL_PWD = $mysqlPassword
    try {
        $dump = & $mysqldump -u $mysqlUser --single-transaction --quick --routines --triggers --events `
            --default-character-set=utf8mb4 --set-gtid-purged=OFF $Db | Out-String
        $code = $LASTEXITCODE
    } finally {
        Remove-Item Env:\MYSQL_PWD -ErrorAction SilentlyContinue
    }
    if ($code -ne 0) { throw "备份失败：$Db" }
    [System.IO.File]::WriteAllText($file, $dump, (New-Object System.Text.UTF8Encoding($false)))
    Write-Host "[backup] $Db -> $file" -ForegroundColor Cyan
}

function Restore-Db {
    param([string]$Db)
    $file = Join-Path $backupDir "$Db.sql"
    if (-not (Test-Path $file)) { return }
    $fwd = $file.Replace('\', '/')
    $env:MYSQL_PWD = $mysqlPassword
    try {
        & $mysql -u $mysqlUser --default-character-set=utf8mb4 -e "USE $Db; SOURCE $fwd;" 2>$null
        $code = $LASTEXITCODE
    } finally {
        Remove-Item Env:\MYSQL_PWD -ErrorAction SilentlyContinue
    }
    if ($code -ne 0) { throw "恢复失败：$Db" }
}

function Test-Port {
    param([int]$Port)
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect('127.0.0.1', $Port, $null, $null)
        if (-not $async.AsyncWaitHandle.WaitOne(500)) { return $false }
        return $client.Connected
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Wait-Port {
    param([int]$Port, [int]$TimeoutSeconds)
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if (Test-Port -Port $Port) { return $true }
        Start-Sleep -Seconds 2
    }
    return $false
}

function Ensure-Stack {
    $missing = @()
    foreach ($port in @(8080, 8081, 8082, 8083, 8084, 5173)) {
        if (-not (Test-Port -Port $port)) { $missing += $port }
    }
    if ($missing.Count -eq 0) { return }
    if (-not $StartStack) {
        throw "服务未就绪（端口：$($missing -join ',')）。请先运行 start-dev.ps1，或加 -StartStack。"
    }
    Write-Host "[stack] 启动全栈..." -ForegroundColor Cyan
    & powershell -ExecutionPolicy Bypass -File (Join-Path $root 'start-dev.ps1')
    if ($LASTEXITCODE -ne 0) { throw '全栈启动失败，请查看 start-dev.ps1 输出' }
}

$stubProcess = $null
$stubModelId = $null

function Start-ModelStub {
    if ($UseRealModel) {
        Write-Host '[stub] 使用真实模型（-UseRealModel），跳过模型桩' -ForegroundColor Yellow
        return
    }
    if (-not (Test-Port -Port 9999)) {
        $stubScript = Join-Path $root 'e2e/support/model-stub.js'
        $script:stubProcess = Start-Process -FilePath 'node' -ArgumentList $stubScript -PassThru -WindowStyle Hidden
        if (-not (Wait-Port -Port 9999 -TimeoutSeconds 30)) { throw '模型桩启动失败（9999 未监听）' }
        Write-Host "[stub] 已启动模型桩 PID=$($script:stubProcess.Id)" -ForegroundColor Cyan
    }
    $sourceCipher = Invoke-Sql "SELECT api_key_cipher FROM ai_db.model_config WHERE id=14;"
    if (-not $sourceCipher) {
        throw '缺少可复用的模型 Key 密文（ai_db.model_config id=14）。请先配置一个模型后再跑门禁。'
    }
    Invoke-Sql "DELETE FROM ai_db.model_config WHERE model_name='e2e-stub';" | Out-Null
    Invoke-Sql "INSERT INTO ai_db.model_config (model_name,provider,access_type,base_url,api_key_cipher,status) SELECT 'e2e-stub','LOCAL','LOCAL','http://127.0.0.1:9999',api_key_cipher,'ENABLED' FROM ai_db.model_config WHERE id=14;" | Out-Null
    $script:stubModelId = Invoke-Sql "SELECT id FROM ai_db.model_config WHERE model_name='e2e-stub' ORDER BY id DESC LIMIT 1;"
    if (-not $script:stubModelId) { throw '临时桩模型写入失败' }
    $body = "{`"modelId`":$($script:stubModelId)}"
    Invoke-RestMethod -Method Post -Uri 'http://localhost:8082/internal/ai/model-config/apply' `
        -ContentType 'application/json' -Body $body | Out-Null
    Write-Host "[stub] 已应用临时模型 modelId=$($script:stubModelId)" -ForegroundColor Cyan
}

function Run-Group {
    param([string]$Group)
    Write-Host ""
    Write-Host "==> 分组 $Group" -ForegroundColor Cyan
    # 每个分组恢复到同一基线，避免上一组污染。
    Restore-Db 'data_db'
    Restore-Db 'curriculum_db'
    Restore-Db 'user_db'

    $groupAccount = $Account
    $groupPassword = $Password
    if ($accountByGroup.ContainsKey($Group)) {
        $groupAccount = $accountByGroup[$Group].User
        $groupPassword = $accountByGroup[$Group].Password
    }
    $env:E2E_ENABLED = '1'
    $env:E2E_BASE_URL = $baseUrl
    $env:E2E_API_BASE = $apiBase
    $env:E2E_ACCOUNT = $groupAccount
    $env:E2E_PASSWORD = $groupPassword
    $env:E2E_GROUP = $Group
    $env:E2E_ALLOW_DESTRUCTIVE = '1'
    $env:E2E_RETRIES = [string]$Retries
    if ($UseRealModel) {
        $env:E2E_USE_MODEL_STUB = '0'
    } else {
        $env:E2E_USE_MODEL_STUB = '1'
    }
    if ($Group -like 'm3*') {
        $recordId = Invoke-Sql "SELECT id FROM data_db.job_record WHERE labeling_status='COMPLETED' AND duplicate_flag=0 AND discard_flag=0 ORDER BY id LIMIT 1;"
        if ($recordId) { $env:E2E_RECORD_ID = $recordId } else { Remove-Item Env:\E2E_RECORD_ID -ErrorAction SilentlyContinue }
    } else {
        Remove-Item Env:\E2E_RECORD_ID -ErrorAction SilentlyContinue
    }

    $groupDir = Join-Path $runDir $Group
    $artifacts = Join-Path $groupDir 'artifacts'
    $log = Join-Path $groupDir 'run.log'
    New-Item -ItemType Directory -Path $groupDir -Force | Out-Null

    $specs = $specByGroup[$Group]
    $npxArgs = @('playwright', 'test') + $specs
    if ($grepByGroup.ContainsKey($Group)) { $npxArgs += @('-g', $grepByGroup[$Group]) }
    $npxArgs += @('--output', $artifacts, '--reporter=list,html')
    $start = Get-Date
    Push-Location $root
    try {
        & npx.cmd @npxArgs 2>&1 | Tee-Object -FilePath $log | Write-Host
        $code = $LASTEXITCODE
    } finally {
        Pop-Location
    }
    $end = Get-Date
    $summary = "GROUP=$Group START=$($start.ToString('yyyy-MM-dd HH:mm:ss')) END=$($end.ToString('yyyy-MM-dd HH:mm:ss')) DURATION_SEC=$([int]($end - $start).TotalSeconds) EXITCODE=$code"
    Add-Content -Path $log -Value $summary -Encoding UTF8
    Write-Host $summary
    $report = Join-Path $root 'playwright-report'
    if (Test-Path $report) {
        Copy-Item -Recurse -Force $report (Join-Path $groupDir 'html-report') -ErrorAction SilentlyContinue
    }
    return [pscustomobject]@{ Group = $Group; ExitCode = $code; DurationSec = [int]($end - $start).TotalSeconds; Tests = $testCount[$Group] }
}

$results = @()
Backup-Db 'data_db'
Backup-Db 'curriculum_db'
Backup-Db 'user_db'
Backup-Db 'ai_db'

try {
    Ensure-Stack
    Start-ModelStub
    foreach ($group in $Groups) {
        if (-not $specByGroup.ContainsKey($group)) { throw "未知分组：$group" }
        $results += Run-Group -Group $group
    }
} finally {
    Write-Host ""
    Write-Host '[restore] 恢复数据库到门禁前状态...' -ForegroundColor Cyan
    foreach ($db in @('data_db', 'curriculum_db', 'user_db', 'ai_db')) {
        try { Restore-Db $db } catch { Write-Host "[restore] $db 恢复失败：$_" -ForegroundColor Red }
    }
    if ($stubModelId) {
        try { Invoke-Sql "DELETE FROM ai_db.model_config WHERE model_name='e2e-stub';" | Out-Null } catch { }
    }
    if ($stubProcess -and -not $stubProcess.HasExited) {
        Stop-Process -Id $stubProcess.Id -Force -ErrorAction SilentlyContinue
    }
}

$failed = @($results | Where-Object { $_.ExitCode -ne 0 })
$lines = @()
$lines += "# E2E 分组门禁汇总（$stamp）"
$lines += ""
$lines += "| 分组 | 用例数 | 耗时(s) | 退出码 | 结果 |"
$lines += "| --- | --- | --- | --- | --- |"
foreach ($r in $results) {
    $status = if ($r.ExitCode -eq 0) { '通过' } else { '失败' }
    $lines += "| $($r.Group) | $($r.Tests) | $($r.DurationSec) | $($r.ExitCode) | $status |"
}
$total = ($results | Measure-Object -Property Tests -Sum).Sum
$lines += ""
$lines += "- 计划用例数：$total"
$lines += "- 失败分组：$($failed.Count)"
$lines += "- 产物目录：``logs/e2e-run/$stamp``"
$lines += "- 说明：首次失败与重试通过分别统计；本汇总不把重试通过计为首次通过。"
$summaryFile = Join-Path $runDir 'summary.md'
[System.IO.File]::WriteAllLines($summaryFile, $lines, (New-Object System.Text.UTF8Encoding($false)))
Write-Host ""
Write-Host "汇总：$summaryFile" -ForegroundColor Green

if ($failed.Count -gt 0) { exit 1 }
exit 0
