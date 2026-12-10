param(
    [switch]$WithTests
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$failed = @()

function Invoke-Step {
    param(
        [string]$Name,
        [string]$WorkDir,
        [scriptblock]$Action
    )
    Write-Host "==> $Name" -ForegroundColor Cyan
    Push-Location $WorkDir
    try {
        & $Action
        if ($LASTEXITCODE -ne 0) {
            throw "exit code $LASTEXITCODE"
        }
    } catch {
        Write-Host "FAILED: $Name - $_" -ForegroundColor Red
        $script:failed += $Name
    } finally {
        Pop-Location
    }
}

$frontend = Join-Path $root "frontend"
$backend = Join-Path $root "backend"

Invoke-Step "frontend typecheck" $frontend { npm run typecheck }
Invoke-Step "frontend lint" $frontend { npm run lint }
Invoke-Step "frontend tests" $frontend { npm test }
Invoke-Step "frontend build" $frontend { npm run build }

if ($WithTests) {
    Invoke-Step "backend tests (requires full stack)" $backend { mvn -q test }
} else {
    Invoke-Step "backend compile" $backend { mvn -q -DskipTests compile }
}

if ($failed.Count -gt 0) {
    Write-Host ""
    Write-Host ("GATE FAILED: " + ($failed -join ", ")) -ForegroundColor Red
    exit 1
}

Write-Host ""
Write-Host "GATE PASSED." -ForegroundColor Green
