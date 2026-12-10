$ErrorActionPreference = "Stop"

$targets = [ordered]@{
    gateway            = 8080
    user-service       = 8081
    ai-service         = 8082
    data-service       = 8083
    curriculum-service = 8084
}
$required = @("jvm_memory_used_bytes", "http_server_requests_seconds_count")
$failed = @()

foreach ($name in $targets.Keys) {
    $port = $targets[$name]
    $url = "http://localhost:$port/actuator/prometheus"
    try {
        $body = (Invoke-WebRequest -UseBasicParsing -Uri $url -TimeoutSec 10).Content
        $missing = @()
        foreach ($metric in $required) {
            if ($body -notmatch [regex]::Escape($metric)) {
                $missing += $metric
            }
        }
        if ($missing.Count -gt 0) {
            Write-Host "FAIL $name missing: $($missing -join ', ')" -ForegroundColor Red
            $failed += $name
        } else {
            Write-Host "PASS $name ($url)" -ForegroundColor Green
        }
    } catch {
        Write-Host "FAIL $name unreachable: $_" -ForegroundColor Red
        $failed += $name
    }
}

if ($failed.Count -gt 0) {
    Write-Host ("METRICS CHECK FAILED: " + ($failed -join ", ")) -ForegroundColor Red
    exit 1
}

Write-Host "METRICS CHECK PASSED." -ForegroundColor Green
