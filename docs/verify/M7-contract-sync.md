# M7 前后端契约同步记录（T263）

> 依据：`plan.md` v3.41.0 §3.3（前端类型与后端 VO 一一对应，唯一契约来源）。
> 检查脚本：`scripts/check-contract.ps1`（比对后端 `record` 组件名是否出现在对应前端 TypeScript 类型中）。

## 1. 执行记录

命令：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/check-contract.ps1
```

结果：**通过（契约差异 0 条）**。

## 2. 覆盖范围（v3.41.0 新增/变更接口）

| 后端契约 | 前端类型 | 结果 |
| --- | --- | --- |
| `ReportVO` | `api/reports.ts#ReportItem` | 一致 |
| `ReportDetailVO` | `api/reports.ts#ReportDetail` | 一致 |
| `ReportCmd` | `api/reports.ts#ReportCommand` | 一致 |
| `AnnualStatsVO` | `api/reports.ts#AnnualStats` | 一致 |
| `ThreeYearVO` | `api/reports.ts#ThreeYearStats` | 一致 |
| `ReviewProgressVO` | `api/reports.ts#ReviewProgress` | 一致 |
| `ReviewOpinionVO` | `api/reports.ts#ReviewOpinion` | 一致 |
| `AchievementVO` | `api/reports.ts#AchievementItem` | 一致 |
| `DashboardExportCmd` | `api/exports.ts#DashboardExportCommand` | 一致 |
| `SuggestionExportCmd` | `api/exports.ts#SuggestionExportCommand` | 一致 |
| `ModelVO` | `api/models.ts#ModelItem` | 一致 |
| `RoutePolicyVO` | `api/models.ts#RoutePolicy` | 一致 |
| `QuotaVO` | `api/models.ts#ModelQuotaInfo` | 一致 |

## 3. 未执行项

- 基于 Knife4j/OpenAPI 的运行时快照 diff **本次未执行**（未启动全部服务并导出 OpenAPI）。
- 说明：脚本为字段存在性检查，不覆盖枚举取值与可空性语义；枚举与空值口径由前后端测试用例共同约束（见 `M7-AC-regression.md`）。
