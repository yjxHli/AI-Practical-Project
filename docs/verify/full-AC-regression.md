# 全量 AC 回归记录（T264）

> 依据：`spec.md` §7（当前 93 条 AC）、`tasks.md` 附录 A 全覆盖核对表、`plan.md` v3.91.0、`constitution.md` v3.2。
> 执行日期：2026-12-01。回归环境：本机全栈（MySQL/Redis/RocketMQ/Nacos + 5 服务 + 前端 5173）。

> **2026-12-04 状态更新（本文 §2~§4 为 2026-12-01 历史回归记录，保留备查，不再作为当前唯一结论）**
>
> - 当前前端自动化：`npm test` **51 个文件 / 328 用例全部通过**（2026-12-04 复跑，含课程附件上下传测试）；`npm run typecheck` 与 `npm run lint`（零警告）通过；生产构建成功。
> - **M1 E2E 已执行**：`e2e/m1-smoke.spec.ts` **4 passed**（AC-01/02/03/30/31/33/65/66/73/74/75/76/92），详见 `M1-AC-regression.md`。
> - **M4 E2E 已执行**：`e2e/m4-dashboard.spec.ts` **4 passed**（AC-14~20/33/34/35/37/38/40/72/96/97），详见 `M4-AC-regression.md`。
> - **T355 浏览器解析阈值已执行**：`e2e/m2-parse-limit.spec.ts` **3 passed**（≤50MB 本地解析、>50MB 转后台、解析异常兜底、控制台 0 错误）；`importFilePreview.test.ts` 7 用例通过。
> - **T358 AC-99 已执行**：`e2e/m2-ac99-analysis.spec.ts` **1 passed**；真实模型 `deepseek-flash`（modelId=14）完成批量打标与导入分析（`ai_call_log` 3896/3897 SUCCESS）；非计算机“销售经理”`job_family=NULL`，未进入标签与 AI 分析；课程技能点不可用由 `ImportAnalysisServiceTest` 通过（退出码 0）。
> - **T349 真实模型回归**：模型连通性 324ms 成功；真实 API 模式已完成 2 条记录打标与导入分析，写入 `job_family=SOFTWARE_RD`；后端 `mvn -q test` 与前端全量结果见 §2。
> - **课程附件前端入口（列表/上传/下载）**已补齐，AC-32 页面能力可用；CI 门禁见 `.gitlab-ci.yml` 与 `scripts/ci-local.ps1`。
> - **>50MB 后端流式解析**：浏览器端超限提示已验证；>50MB 后端实际解析仍记录为待验证。
> - **AI 模型**：真实模型已启用并可完成打标/分析；不再仅做逻辑审查。

## 1. 结论口径

| 结论 | 含义 |
| --- | --- |
| 自动化通过 | 单测/契约/组件/集成测试全绿，且无已知偏差 |
| 自动化通过（部分） | 主行为断言通过，但有已记录的显式偏差（见 §4） |
| 自动化通过（E2E 未执行） | 自动化测试全绿；对应 Playwright E2E 未运行（2026-11-30 用户裁决：全量 E2E 不强制），**跳过不等于通过** |
| 人工核对 | 无自动化断言，按代码/环境核对 |
| 缺口 | 未满足或缺少输入 |

## 2. 回归执行摘要

| 项目 | 命令 | 结果 |
| --- | --- | --- |
| 后端全量 | `cd backend; mvn -q test` | exit 0；common 25、gateway 48、user 113、ai 140、data 652、curriculum 87，合计 **1065 用例，0 失败 0 错误 0 跳过** |
| 后端全量（2026-12-04 复跑） | `cd backend; mvn -q test` | exit 0；全部模块测试通过（含 `ImportAnalysisServiceTest` 课程技能点不可用用例） |
| 前端全量（2026-12-04 复跑） | `cd frontend; npm test` | 51 文件 / **328 用例**全部通过；typecheck、lint 零警告；生产构建成功 |
| 前端全量 | `cd frontend; npm test` | **46 个文件、275 用例全部通过** |
| 契约同步 | `scripts/check-contract.ps1` | 0 差异（见 `M7-contract-sync.md`） |
| 运行冒烟 | 网关 + 前端 | 管理员登录、`/admin` 模型配置列表、`/reports` 报告库与运行导出均通过 |

E2E 状态：M1/M4/M2 解析阈值/AC-99 已于 2026-12-04 夜间执行并通过（M1 4/4、M4 4/4、T355 3/3、T358 1/1）；M2/M3/M6 其余用例脚本已修复登录选择器，待统一回归；M5 已于 2026-12-01 两次复跑通过。**其余未执行 E2E 不作为 AC 通过依据。**

## 3. AC 逐条结论（2026-12-01 历史口径 91/91；当前 spec 为 93 条）

### 3.1 M1 用户域与系统管理（13 条）

| AC | 结论 | 证据 |
| --- | --- | --- |
| AC-01 | 自动化通过（E2E 未执行） | `AuthControllerTest`、`AuthServiceTest`、`JwtServiceTest` |
| AC-02 | 自动化通过（E2E 未执行） | `AuthServiceTest`（错误凭据不建会话）、`AuthControllerTest` |
| AC-03 | 自动化通过（E2E 未执行） | `RbacServiceTest`、`PermissionCheckTest`、`PermissionMatrixControllerTest`、`usePermission.test.ts`、`router/guard.test.ts` |
| AC-30 | 自动化通过（E2E 未执行） | `AuditQueryServiceTest`、`AuditControllerTest`、`AuditPanel.test.ts`（只读、导出） |
| AC-31 | 人工核对 | 路由与权限矩阵核查：业务数据无审批入口，仅关键操作复核 `/api/v1/admin/approvals`；M1 E2E 未执行 |
| AC-33 | 自动化通过（E2E 未执行） | `BrandStatsServiceTest`、`BrandStatsControllerTest`、`LoginView.test.ts` |
| AC-65 | 自动化通过（E2E 未执行） | `AccountServiceTest`、`AccountControllerTest`、`AccountPanel.test.ts` |
| AC-66 | 自动化通过（E2E 未执行） | `AuditQueryServiceTest`、`AuditCleanupJobTest`、`AuditControllerTest`、`AuditPanel.test.ts` |
| AC-73 | 自动化通过（E2E 未执行） | `AccountServiceTest`（所属城市）、`AccountPanel.test.ts`；【本地】判定见 `RegionCompareServiceTest` |
| AC-74 | 自动化通过（E2E 未执行） | `PermissionCheckTest`、`PermissionMatrixControllerTest`、`router/guard.test.ts`、`MainLayout.test.ts` |
| AC-75 | 自动化通过（E2E 未执行） | `PermissionMatrixControllerTest`、`RbacServiceTest`（17 权限点 × 6 角色只读矩阵） |
| AC-76 | 自动化通过（E2E 未执行） | `AccountStatsServiceTest`、`AccountOverviewTest` |
| AC-92 | 自动化通过 | `ApprovalServiceTest`、`ApprovalControllerTest`；2026-12-01 运行验收：提交返回 `approvalId=1`、列表 `PENDING`、同人驳回 403（提交人互斥） |

### 3.2 M2 导入主链路（16 条）

| AC | 结论 | 证据 |
| --- | --- | --- |
| AC-04 | 自动化通过（E2E 未执行） | `ImportSamplesIntegrationTest` 7/7、`MappingConfirmServiceTest`、`SourceTableDetectorTest`；2026-12-01 字段扩展：`ImportFileParserTest`（A~G 全字段别名/字典 32 项）、`ImportValidateServiceTest`（8 个岗位扩展字段 + 3 个企业字段落库）；真实链路实测：上传含全字段 CSV → 确认映射 → 入库后 `company` 3 字段与 `job_record` 8 字段与源值一致（测试数据已清理） |
| AC-05 | 自动化通过（E2E 未执行） | `MappingConfirmServiceTest`、`ImportTaskServiceTest`（放弃匹配终止且不部分入库）、`ImportView.test.ts`、`MappingPanel.test.ts`（保存映射后自动校验）；2026-12-01 浏览器实测上传样本文件生成任务后可放弃删除且无临时/正式残留 |
| AC-06 | 自动化通过（E2E 未执行） | `ImportValidateServiceTest`（判重标记、不计有效统计） |
| AC-07 | 自动化通过（E2E 未执行） | `ImportFileParserTest`、`ImportValidateServiceTest`（显式报错不部分入库） |
| AC-55 | 自动化通过（E2E 未执行） | `ImportTaskStateMachineTest`、`ImportTimeoutCleanupJobTest`、`ImportResultServiceTest` |
| AC-56 | 自动化通过（E2E 未执行） | `ImportValidateServiceTest`（含零有效记录：不投递空打标、ANALYZING→COMPLETED）、`ImportResultServiceTest`（临时表废弃、四统计）、`StepValidatePanel.test.ts`（校验结果页复用批次面板+异常导出） |
| AC-77 | 自动化通过（E2E 未执行） | `FieldMappingServiceTest#t311_*`（别名置信度 100）、`ImportFileParserTest` |
| AC-78 | 自动化通过（E2E 未执行） | `MappingSuggestionAdapterTest`、`FieldMappingServiceTest`（置信度/来源/待确认）、`MappingViewServiceTest`（文件元信息）、`MappingPanel.test.ts`（文件信息条/匹配进度/示例值/匹配方式/状态列；浏览器实测 291 KB·52 条记录、自动匹配 9/13、4 个待确认） |
| AC-79 | 自动化通过（E2E 未执行） | `ImportTaskStateMachineTest`、`TaskList.test.ts`（五态） |
| AC-80 | 自动化通过（E2E 未执行） | `ImportResultServiceTest`、`ImportResultControllerTest`、`ImportResultPanel.test.ts`；`ImportAnalysisServiceTest`（四阶段推导/本批指标）、`StepAnalysisPanel.test.ts`、`StepCompletePanel.test.ts`；2026-12-01 浏览器核对完成页（IMP-20261201-001 / 42 条 / 84.0%） |
| AC-81 | 自动化通过（E2E 未执行） | `ImportSpecControllerTest`（导入规范与 32 字段字典）、`ImportView.test.ts` |
| AC-82 | 自动化通过（E2E 未执行） | `FieldRecognitionControllerTest`、`ImportOverview.test.ts`（三识别率与高风险提示） |
| AC-83 | 自动化通过（E2E 未执行） | `ImportOverviewServiceTest`、`ImportOverviewControllerTest`、`TaskList.test.ts` |
| AC-86 | 自动化通过（E2E 未执行） | `ImportUploadControllerTest`、`ImportBatchProcessorTest`、`ChunkUploader.test.ts`（选择文件不立即上传、下一步才分片上传、未选文件禁用）；E2E 仅前端路由模拟，真实超限/续传未跑 |
| AC-87 | 自动化通过（E2E 未执行） | `ImportBatchProcessorTest`、`ImportConfigValidationTest`（500MB 分批） |
| AC-88 | 自动化通过（E2E 未执行） | `ImportSerialLockTest`、`ImportTaskServiceTest`（单任务串行） |

### 3.3 M3 异步打标与标签治理（12 条）

| AC | 结论 | 证据 |
| --- | --- | --- |
| AC-08 | 自动化通过（E2E 未执行） | `TagMappingServiceTest`、`TagAdminPanel.test.ts`（新建即生效、修改/合并影响口径） |
| AC-09 | 自动化通过（E2E 未执行） | `TaggingResultConsumerTest`、`ImportValidateServiceTest#t312_*`、`InternalTagControllerTest` |
| AC-10 | 自动化通过（E2E 未执行） | `TagMappingServiceTest`、`TagMappingControllerTest`（未映射标记、校正留痕） |
| AC-11 | 自动化通过（E2E 未执行） | `SkillExtractServiceTest`（技能/工具/工程能力三类抽取） |
| AC-12 | 自动化通过（E2E 未执行） | `TaggingRetryServiceTest`、`TaggingRetryControllerTest`、`TaggingConsumerTest` |
| AC-13 | 自动化通过（E2E 未执行） | `JobFamilyServiceTest`、`JobFamilyCorrectionTest`（人工优先、未打标不计有效职位） |
| AC-57 | 自动化通过（E2E 未执行） | `TaggingResultConsumerTest`、`ImportResultServiceTest`；2026-12-01 模型链路补齐：`TaggingConsumerTest`（重试耗尽回发 FAILED）、`TaggingRetryServiceTest`（重试释放幂等键）、`ModelAdminServiceTest`（启用即载入/启动自愈）、`ModelRouteServiceTest`（优先已启用已载入模型）；真实链路实测导入后自动完成打标（任务 COMPLETED、技能标签落库，测试数据已清理） |
| AC-58 | 自动化通过（E2E 未执行） | `ImportOverviewServiceTest`、`ImportTaskServiceTest` |
| AC-59 | 自动化通过（E2E 未执行） | `DataQualityServiceTest`、`QualityLedgerTest`、`DataQualityControllerTest` |
| AC-67 | 自动化通过（E2E 未执行） | `TagMergeServiceTest`、`TagMergeControllerTest` |
| AC-84 | 自动化通过（E2E 未执行） | `TaggingRetryServiceTest`、`TaggingConsumerTest`（失败显式、不伪造成功） |
| AC-85 | 自动化通过（E2E 未执行） | `StatsQueryPolicyTest`（INV-09 断言：计入总量、不计有效职位与 AI 协同占比）、`StatsQueryPolicyIntegrationTest` |

### 3.4 M4 产业数据看板（15 条）

| AC | 结论 | 证据 |
| --- | --- | --- |
| AC-14 | 自动化通过（E2E 未执行） | `DashboardFilterTest`、`DashboardServiceTest`、`DashboardView.test.ts` |
| AC-15 | 自动化通过（E2E 未执行） | `StatsCalculatorTest`、`DashboardServiceTest`（INV-06 去重与时间归属） |
| AC-16 | 自动化通过（E2E 未执行） | `StatsCalculatorTest`（年度同比/环比） |
| AC-17 | 自动化通过（E2E 未执行） | `StatsCalculatorTest`（无数据显式 null/无法计算） |
| AC-18 | 自动化通过（E2E 未执行） | `SkillHeatCardServiceTest`、`SkillHeatCardControllerTest`、`SkillHeatMapperIntegrationTest` |
| AC-19 | 自动化通过（E2E 未执行） | `ShortageServiceTest`、`TrendShortage.test.ts`（双向紧缺） |
| AC-20 | 自动化通过（E2E 未执行） | `StatsQueryPolicyTest`、`StatsQueryPolicyIntegrationTest`（重复不进任何统计） |
| AC-34 | 自动化通过（E2E 未执行） | `router/guard.test.ts`、`MainLayout.test.ts`、`DashboardView.test.ts`（默认落地看板） |
| AC-35 | 自动化通过（E2E 未执行） | `JobTrendServiceTest`、`JobTrendControllerTest`、`JobTrendChart.test.ts` |
| AC-37 | 自动化通过（E2E 未执行） | `DashboardServiceTest`、`DashboardView.test.ts`（需求量降序、无紧缺指数/状态列） |
| AC-38 | 自动化通过（E2E 未执行） | `DataQualityCardServiceTest`、`DataQualityCardControllerTest`、`TargetCompanyServiceTest` |
| AC-40 | 自动化通过（E2E 未执行） | `DashboardView.test.ts`（查看全部/城市下钻/进入岗位分析跳转） |
| AC-72 | 自动化通过（E2E 未执行） | `BrandStatsServiceTest`、`BrandStatsControllerTest`、`TargetCompanyServiceTest` |
| AC-96 | 自动化通过（E2E 未执行） | `SkillRankingServiceTest`、`SkillRankingControllerTest`（综合得分/新晋） |
| AC-97 | 自动化通过（E2E 未执行） | `RegionCompareServiceTest`、`RegionCompareControllerTest`（TOP6/【本地】/极差） |

### 3.5 M5 课程服务（6 条）

| AC | 结论 | 证据 |
| --- | --- | --- |
| AC-21 | 自动化通过 | `CourseSystemServiceTest`、`CourseSystemControllerTest`、`CoursesView.test.ts`；E2E M5-01 于 2026-11-30 通过（记录见 `M5-AC-regression.md`） |
| AC-22 | 自动化通过 | `CourseServiceTest`、`CourseControllerTest`、`SyllabusExportServiceTest`（PDF/Excel×单课程/整体系）、`CoursesView.test.ts`；E2E 含大纲预览与三次下载断言 |
| AC-23 | 自动化通过 | `SkillPointServiceTest`、`SkillPointControllerTest`、`CoursesView.test.ts`；同上 E2E |
| AC-52 | 自动化通过 | `CourseOverviewServiceTest`、`CoursesView.test.ts`（覆盖率分母 0 显式 null）；同上 E2E |
| AC-53 | 自动化通过 | `IndustryTagSyncServiceTest`、`CourseUpdateControllerTest`；同上 E2E |
| AC-54 | 自动化通过 | `UpdatePromptServiceTest`、`CourseUpdateSuggestionServiceTest`（data/curriculum 双侧）、`CoursesView.test.ts`（六状态/高优先级/生成建议回显编号）；E2E 生成 `ADJ-20261201-005` |

> 注：M5 E2E 夹具（`E2ECovered`/`E2EGrow`）已于 2026-12-01 重建并复跑通过（`1 passed (7.1s)`），执行后已还原 `data_db` 原样本并清理课程库 E2E 数据；复跑步骤见 `M5-AC-regression.md` §4。

### 3.6 M6 专业调整建议与岗位技能分析（14 条）

| AC | 结论 | 证据 |
| --- | --- | --- |
| AC-24 | 自动化通过（E2E 未执行） | `SuggestionPreCheckServiceTest`、`SuggestionGenerateServiceTest`、`SuggestionTaskStoreTest`、`SuggestionControllerTest`、`SuggestionsView.test.ts` |
| AC-25 | 自动化通过（E2E 未执行） | `SuggestionListServiceTest`、`SuggestionListControllerTest`、`InsightSuggestionServiceTest`、`SuggestionsView.test.ts` |
| AC-26 | 自动化通过（E2E 未执行） | `SuggestionAdoptServiceTest`、`SuggestionControllerTest`、`stores/suggestion.test.ts`（INV-05 仅改状态） |
| AC-41 | 自动化通过（E2E 未执行） | `AnalysisView.test.ts`、`stores/analysis.test.ts`、`api/dashboard.test.ts`（KPI 联动/微型折线/重置） |
| AC-42 | 自动化通过（E2E 未执行） | `AnalysisView.test.ts`、`SkillJobMatrixControllerTest`（结构 Tab、紧缺阈值、双向钻取） |
| AC-43 | 自动化通过（E2E 未执行） | `SkillTrendServiceTest`、`SkillTrendControllerTest`、`AnalysisView.test.ts` |
| AC-44 | 自动化通过（E2E 未执行） | `SkillJobMatrixServiceTest`、`SkillJobMatrixControllerTest`、`AnalysisView.test.ts` |
| AC-45 | 自动化通过（E2E 未执行） | `InsightSuggestionServiceTest`、`InsightToSuggestionTest`、`stores/analysis.test.ts` |
| AC-46 | 自动化通过（E2E 未执行） | `AnalysisExportServiceTest`、`AnalysisExportControllerTest`、`api/analysis.test.ts`、`AnalysisView.test.ts` |
| AC-47 | 自动化通过（E2E 未执行） | `SuggestionListServiceTest`、`SuggestionListControllerTest`、`SuggestionsView.test.ts`（类型 Tab/统计卡） |
| AC-48 | 自动化通过（E2E 未执行） | `SuggestionEvidenceServiceTest`、`SuggestionEvidenceControllerTest`、`SuggestionsView.test.ts` |
| AC-49 | 自动化通过（E2E 未执行） | `AdjustmentWindowServiceTest`、`AdjustmentWindowTest`、`SuggestionsView.test.ts` |
| AC-50 | 自动化通过（部分） | `SuggestionImpactServiceTest`、`SuggestionImpactTest`、`SuggestionsView.test.ts`；覆盖学生数/参与教师数无数据来源，返回 null 显式“无数据”（见 §4） |
| AC-98 | 自动化通过（E2E 未执行） | `PredictionModelServiceTest`、`InternalAiPredictionTest`、`PredictionPanel.test.ts`、`AnalysisView.test.ts` |

### 3.7 M7 报告成果与模型配置（12 条）

| AC | 结论 | 证据 |
| --- | --- | --- |
| AC-32 | 自动化通过 | `ReportServiceTest`、`ReportControllerTest`、`ReportsView.test.ts`；运行验收创建 `RPT-20261201-002` |
| AC-60 | 自动化通过 | `ReportLibraryControllerTest`、`ReportsView.test.ts`；运行验收 `GET /reports/2` 200 |
| AC-61 | 自动化通过 | `AnnualStatsServiceTest`、`ReportsView.test.ts`；运行验收 `annual-stats` 200 |
| AC-62 | 自动化通过 | `ThreeYearControllerTest`、`ReportsView.test.ts`；运行验收 `three-year` 200 |
| AC-63 | 自动化通过（部分） | `ReportReviewServiceTest`、`ReportsView.test.ts`（四级流程展示、专家意见追加）；运行验收 `review-progress` 200 |
| AC-64 | 自动化通过（部分） | `AchievementServiceTest`、`ReportsView.test.ts`；台账导出按 spec 本期不实现 |
| AC-69 | 自动化通过 | `ModelAdminControllerTest`、`ModelConfigPanel.test.ts`；运行验收新增模型、Key 不回显 |
| AC-70 | 自动化通过 | `ModelRouteControllerTest`、`ModelConfigPanel.test.ts`；运行验收路由策略保存/回读（主 1/备 2/启停） |
| AC-71 | 自动化通过 | `ModelQuotaControllerTest`、`QuotaGuardTest`、`QuotaMonthlyJobTest`、`ModelConfigPanel.test.ts`；运行验收配额保存/回读 |
| AC-89 | 自动化通过 | `ReportExportServiceTest`、`ReportExportControllerTest`、`ExportActions.test.ts`；运行验收 PDF 27,290B、Excel 中文正确 |
| AC-90 | 自动化通过（部分） | `DashboardExportServiceTest`、`ExportActions.test.ts`；导出范围为岗位需求总量统计卡（见 §4） |
| AC-91 | 自动化通过（部分） | `SuggestionExportServiceTest`、`ExportActions.test.ts`；`reportId` 无关联模型，显式 400（见 §4） |

### 3.8 采集、清洗与溯源（3 条）

| AC | 结论 | 证据 |
| --- | --- | --- |
| AC-93 | 自动化通过 | `CollectTaskServiceTest`、`CollectExecutorTest`、`CollectTaskControllerTest`（增量判重、失败可重试） |
| AC-94 | 自动化通过 | `CleanRuleServiceTest`、`QualityLedgerTest`、`DataQualityControllerTest`（批次查询） |
| AC-95 | 自动化通过 | `TraceabilityServiceTest`、`ImportSamplesIntegrationTest`（来源渠道/时间/出处） |

## 4. 显式偏差与缺口（需评审知悉）

| 项 | 偏差 | 处置 |
| --- | --- | --- |
| AC-50 | 覆盖学生数/参与教师数无数据模型来源 | 按 plan v3.33 返回 `null` 并显式“无数据”，不伪造；待课程侧补数据模型 |
| AC-90 | 看板导出仅含岗位需求总量统计卡 + 筛选条件 | 与看板同口径，未覆盖全部 10 模块；如需扩展需改 spec/plan |
| AC-91 | `reportId` 报告关联导出不支持 | 显式 400；待报告-建议关联模型落地 |
| AC-63 | 评审流程为展示性数据，不实现审批状态机 | 意见仅追加；符合 C-11 裁决 |
| AC-64 | 成果台账导出不实现 | 按 spec 本期范围 |
| E2E | M1/M4 无脚本；M2/M3/M6 未执行；M5 已于 2026-12-01 两次复跑通过（含范围拉回后的大纲导出与生成建议） | 按 2026-11-30 用户裁决不强制全量 E2E；需定向执行时按各里程碑记录前置补齐 |

## 5. 结论

- 2026-12-01 时 91/91 条 AC 均有结论与证据，无“未验证且无记录”的条目；当前 spec 为 93 条，新增/变更条目见文首状态说明。
- 自动化回归：后端 1065 用例、前端 275 用例全部通过；契约同步 0 差异。
- 已知偏差 5 项均为文档化范围收敛或数据模型限制，无未登记缺陷。
- 剩余验证集中在 E2E（按用户裁决不执行）与 `T265` 的运维类人工项，见 `M7-release-checklist.md`。
