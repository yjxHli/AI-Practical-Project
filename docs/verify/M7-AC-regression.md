# M7 全量 AC 回归记录（T264）

> 全量 AC 汇总见 [`full-AC-regression.md`](file:///d:/AI_Coding/forcast_system/docs/verify/full-AC-regression.md)（本文为 2026-11-30 历史口径，当时 91 条；当前 spec 为 93 条）；本文保留 M7 范围逐条明细。

> 依据：`spec.md` v2.24.0 §7、`plan.md` v3.41.0、`tasks.md` Phase 7（T242~T273）。
> 执行日期：2026-11-30。结论口径：**通过** = 有自动化断言证据；**部分** = 主行为已覆盖但有明确偏差；**未自动化** = 需人工按检查单核对。

> **2026-12-04 状态**：本文为历史回归记录（2026-11-30）；当前 AC 总数为 93 条，前端 `npm test` 51 文件 / 328 用例通过，`typecheck`/`lint`（零警告）通过。全量 E2E 待后续统一执行，本文不作为当前唯一交付结论。

## 1. 自动化执行证据

### 后端（全量回归）

```powershell
cd backend
mvn -q test
```

结果（2026-12-01）：**exit 0**；common 25、gateway 48、user 113、ai 135、data 623、curriculum 77，合计 1021 个用例，0 失败 0 错误 0 跳过。

> 此前定向回归命令（`-Dtest=ReportServiceTest,...`）仍保留于版本历史，当前以全量回归为准。

### 前端（全量 Vitest）

```powershell
cd frontend
npx vitest run
```

结果：**Test Files 43 passed (43)，Tests 256 passed (256)**。

## 2. M7 AC 逐条结论

| AC | 结论 | 自动化证据 | 偏差 / 说明 |
| --- | --- | --- | --- |
| AC-32 | 通过 | `ReportServiceTest`、`ReportControllerTest`、`ReportsView.test.ts#AC-32` | 编制入口按角色显隐（数据分析员可编制） |
| AC-60 | 通过 | `ReportLibraryControllerTest`、`ReportsView.test.ts#AC-60` | 在线阅读含封面/目录/摘要/指标卡；报告下载导出由 AC-89 承接 |
| AC-61 | 通过 | `AnnualStatsServiceTest`、`ReportsView.test.ts#AC-61` | 建议执行率分母 0→null；关键结论可跳转分析依据 |
| AC-62 | 通过 | `ThreeYearControllerTest`、`ReportsView.test.ts#AC-62` | 技能点覆盖率取 `progress_pct` 均值，无数据年 null |
| AC-63 | 通过（部分） | `ReportReviewServiceTest`、`ReportsView.test.ts#AC-63` | 四级流程/专家人数/截止/查看情况为展示性读取；意见录入只追加，无流程引擎 |
| AC-64 | 通过（部分） | `AchievementServiceTest`、`ReportsView.test.ts#AC-64` | 五类成果与固定顺序已覆盖；**台账导出按 AC-64 本期不实现** |
| AC-69 | 通过 | `ModelAdminControllerTest`、`ModelConfigPanel.test.ts#AC-69` | API Key 密文保存且不回显；列表不含密钥 |
| AC-70 | 通过 | `ModelRouteControllerTest`、`ModelConfigPanel.test.ts#AC-70` | 主备/连续失败/超时/错误率/启停 |
| AC-71 | 通过（部分） | `ModelQuotaControllerTest`、`QuotaGuardTest`、`QuotaMonthlyJobTest`、`ModelConfigPanel.test.ts#AC-71` | 调用量以 token 已用量统计（无独立调用次数模型）；80%/100% 边界已断言 |
| AC-89 | 通过 | `ReportExportServiceTest`、`ReportExportControllerTest`、`ExportActions.test.ts` | PDF 中文字体优先内嵌系统字体，缺失回退内置 CJK；Word 显式 400 |
| AC-90 | 通过（部分） | `DashboardExportServiceTest`、`ExportActions.test.ts` | 导出内容为岗位需求总量统计卡（复用看板同口径）+ 筛选条件，未导出看板全部 10 模块 |
| AC-91 | 通过（部分） | `SuggestionExportServiceTest`、`ExportActions.test.ts` | `reportId` 无数据模型关联，显式 400；写权限由网关/用户服务控制，data-service 导出接口无写入口，以“无写操作断言”替代 403 断言 |

## 3. 遗留任务补充证据（T310/T311/T314）

| 任务 | 关联 AC | 证据 |
| --- | --- | --- |
| T310 来源表识别 | AC-04、AC-77 | `SourceTableDetectorTest`（A~G 真实表头、未知/并列不误判）；`ImportTaskServiceTest#t310_sourceTableDetectedAndPersisted` |
| T311 映射页别名展示 | AC-77 | `FieldMappingServiceTest#t311_aliasHeaders_preMappedWithoutConfirm`（别名→置信度 100、无需确认） |
| T312 职位标签导入 | AC-08、INV-03 | `ImportValidateServiceTest#t312_importRawTags`（原文保留、类型=技能、来源=IMPORTED、映射建立）、`#t312_importRawTags_idempotent` |
| T313 字段迁移 | H-19 | 已核对本机 `data_db`：`contact_name`/`contact_phone` 存在且类型正确（免执行） |
| T314 七表导入链路 | AC-04、AC-77 | `ImportSamplesIntegrationTest` 7/7（真实样例 A~G：来源识别、临时记录、核心字段） |

> 说明：T314 为服务级集成回归（不启动中间件/UI），按项目 E2E 约定未运行 Playwright UI E2E；T310~T314 均已完成。


## 4. 运行验收证据（2026-12-01，真实服务栈）

| 验收项 | 结果 | 证据 |
| --- | --- | --- |
| 报告编制与导出 | 通过 | 经网关 `POST /api/v1/reports` 创建 `RPT-20261201-002`；`export?format=pdf` 生成 27,290B PDF（`%PDF-` 头、内嵌字体）；Excel 可打开且报告名称/摘要/覆盖周期中文正确 |
| 报告详情/评审/统计/成果接口 | 通过 | `/reports/2`、`/reviews`、`annual-stats`、`three-year`、`achievements` 均 200 |
| 前端页面冒烟 | 通过 | 浏览器登录 `e2e_analyst` 成功；`/reports` 显示“年度统计与关键结论”“报告库”，可见 `RPT-20261201-002（评审中）` |
| 模型配置全接口 | 通过 | `admin/123456` 登录后：新增模型（`modelId=2`，中文名入库编码正确）、`PUT /models/1/status` 启用 → `ENABLED`、`PUT/GET /models/1/quota`（1000000 tokens/80%/IN_APP）、`PUT/GET /models/route-policy`（主 1/备 2/启用=true）均 `code=0`；验收后已将路由策略置为停用，避免影响运行环境 |
| 模型配置库表修复 | 已修复 | 本地 `ai_db.model_config`/`model_quota` 主键列为 `id`，与实体原映射（`model_id`/`quota_id`）不一致导致 500；已改实体 `@TableId(value="id")` 与 `schema-dev.sql` 对齐，接口复测恢复 200 |
| 关键操作复核（AC-92） | 通过（修复后） | `key_operation_approval` 实际主键为 `id`，与 `db-design.md#TABLE-05A` 的 `approval_id` 冲突，提交后按 `approval_id` 查询 404；已修正库表主键并同步 `schema-dev.sql`。复测：`POST /admin/approvals` 返回 `approvalId=1`、列表 `PENDING`、同人驳回返回 403「复核人不得为提交人本人」（证明主键查询已生效）；完整双人通过流程由 `ApprovalServiceTest` 覆盖 |
| M5 课程 E2E | 未通过（前置缺失） | `npx playwright test e2e/m5-courses.spec.ts` 失败于标签候选为空：缺岗位侧技能标签夹具（文档前置 #5），非代码回归 |

## 5. 与 spec 的显式偏差（需评审知悉）

1. **AC-90 导出范围**：看板导出仅包含岗位需求总量统计卡与筛选条件（同口径、非伪造），未覆盖全部看板模块。
2. **AC-91 reportId**：TABLE-24 无报告关联字段，按报告关联导出显式拒绝，待报告关联模型落地后补充。
3. **AC-91 只读/403**：数据服务不承载鉴权，导出接口只读；403 由网关/用户服务角色权限承担，本层以无写操作断言验证。
4. **AC-63 评审流**：`review_progress_json` 为展示性数据，不实现审批状态机；专家意见仅追加。
5. **AC-64 台账导出**：按 spec 本期不实现，页面仅展示。
6. **课程更新完成率/资源完备度**：以 `achievement_ledger` 台账为唯一口径（plan v3.41.0），非课程库实时计算。
