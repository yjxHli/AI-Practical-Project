# 契约同步检查（T263）：后端 VO/record 字段与前端 TypeScript 类型比对
# 以 plan.md#3.3 为约束：前端类型必须与后端 VO 字段一致。
# 用法：powershell -ExecutionPolicy Bypass -File scripts/check-contract.ps1

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

$pairs = @(
    @{ Java = 'backend/data-service/src/main/java/com/xjy/data/model/ReportVO.java';              Ts = 'frontend/src/api/reports.ts'; Type = 'ReportItem' },
    @{ Java = 'backend/data-service/src/main/java/com/xjy/data/model/ReportDetailVO.java';        Ts = 'frontend/src/api/reports.ts'; Type = 'ReportDetail' },
    @{ Java = 'backend/data-service/src/main/java/com/xjy/data/model/ReportCmd.java';             Ts = 'frontend/src/api/reports.ts'; Type = 'ReportCommand' },
    @{ Java = 'backend/data-service/src/main/java/com/xjy/data/model/AnnualStatsVO.java';         Ts = 'frontend/src/api/reports.ts'; Type = 'AnnualStats' },
    @{ Java = 'backend/data-service/src/main/java/com/xjy/data/model/ThreeYearVO.java';           Ts = 'frontend/src/api/reports.ts'; Type = 'ThreeYearStats' },
    @{ Java = 'backend/data-service/src/main/java/com/xjy/data/model/ReviewProgressVO.java';      Ts = 'frontend/src/api/reports.ts'; Type = 'ReviewProgress' },
    @{ Java = 'backend/data-service/src/main/java/com/xjy/data/model/ReviewOpinionVO.java';       Ts = 'frontend/src/api/reports.ts'; Type = 'ReviewOpinion' },
    @{ Java = 'backend/data-service/src/main/java/com/xjy/data/model/AchievementVO.java';         Ts = 'frontend/src/api/reports.ts'; Type = 'AchievementItem' },
    @{ Java = 'backend/data-service/src/main/java/com/xjy/data/model/DashboardExportCmd.java';    Ts = 'frontend/src/api/exports.ts'; Type = 'DashboardExportCommand' },
    @{ Java = 'backend/data-service/src/main/java/com/xjy/data/model/SuggestionExportCmd.java';   Ts = 'frontend/src/api/exports.ts'; Type = 'SuggestionExportCommand' },
    @{ Java = 'backend/ai-service/src/main/java/com/xjy/ai/model/ModelVO.java';                   Ts = 'frontend/src/api/models.ts'; Type = 'ModelItem' },
    @{ Java = 'backend/ai-service/src/main/java/com/xjy/ai/model/RoutePolicyVO.java';             Ts = 'frontend/src/api/models.ts'; Type = 'RoutePolicy' },
    @{ Java = 'backend/ai-service/src/main/java/com/xjy/ai/model/QuotaVO.java';                   Ts = 'frontend/src/api/models.ts'; Type = 'ModelQuotaInfo' }
)

function Get-JavaComponents([string]$path) {
    $text = Get-Content -Raw -Encoding UTF8 $path
    $names = New-Object System.Collections.Generic.List[string]
    foreach ($match in [regex]::Matches($text, 'record\s+\w+\s*\(([\s\S]*?)\)\s*\{')) {
        foreach ($part in $match.Groups[1].Value -split ',') {
            $tokens = [regex]::Matches($part, '[A-Za-z_][A-Za-z0-9_]*')
            if ($tokens.Count -gt 0) {
                $names.Add($tokens[$tokens.Count - 1].Value)
            }
        }
    }
    return $names | Select-Object -Unique
}

$differences = 0
$rows = @()
foreach ($pair in $pairs) {
    $javaPath = Join-Path $root $pair.Java
    $tsPath = Join-Path $root $pair.Ts
    if (-not (Test-Path $javaPath) -or -not (Test-Path $tsPath)) {
        $rows += "MISSING`t$($pair.Java)`t$($pair.Ts)"
        $differences++
        continue
    }
    $tsText = Get-Content -Raw -Encoding UTF8 $tsPath
    foreach ($component in (Get-JavaComponents $javaPath)) {
        if ($tsText -notmatch "\b$([regex]::Escape($component))\b") {
            $rows += "DIFF`t$($pair.Type)`t缺少字段: $component"
            $differences++
        }
    }
}

if ($rows.Count -eq 0) {
    Write-Output '契约同步检查通过：后端 VO 字段均可在前端类型中找到。'
    exit 0
}
$rows | ForEach-Object { Write-Output $_ }
Write-Output "契约差异条数：$differences"
exit 1
