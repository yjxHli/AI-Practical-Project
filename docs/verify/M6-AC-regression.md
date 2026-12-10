# M6 专业调整建议 + 岗位与技能分析 AC 回归记录（T241）

- 执行日期：2026-11-30（单测）；2026-12-01（真实全栈 E2E 复跑）
- 覆盖范围：M6（REQ-19~21、REQ-39、REQ-41~50、REQ-72）
- 依据：`spec.md` v2.24.0（AC-24~26/40~50/98、INV-05、UH-12/15）；`plan.md` v3.40.0；`tasks.md` T205~T241、T304~T309
- 结论：**15 条 AC 中 14 条 PASS、1 条 PARTIAL**；2026-12-01 真实全栈 E2E 三条用例（M6-01/02/03）全部通过。AC-50 的“覆盖学生数/参与教师数”无数据模型来源，按 plan v3.33 显式返回 `null` 并展示“无数据”，其余指标满足。

> **2026-12-04 状态**：本文为历史回归记录（2026-12-01）。建议页生成入口已改为弹窗，分析页 KPI 与“引擎信息块”已按后续裁决调整；`e2e/m6-suggestion-analysis.spec.ts` 选择器已同步，但本轮未重跑 E2E，待后续统一执行全量 E2E 复验。
>
> **2026-12-07 状态**：同日建议编号改为“落库前按编号查找既有记录、命中则复用编号并更新内容（保留已确认状态）”，生成侧改为按当日最大序号取号；m6 组 3/3 通过，0 重试。

## 1. 执行环境与命令

| 项 | 值 |
| --- | --- |
| 数据库 | MySQL 8 本机，`data_db` / `user_db` / `ai_db` / `curriculum_db` |
| 中间件 | Redis、RocketMQ（127.0.0.1:9876）、Nacos（localhost:8848） |
| 服务 | gateway 8080、user-service 8081、ai-service 8082、data-service 8083、curriculum-service 8084、前端 http://localhost:5173 |
| 本地库数据 | E2E 前导入样例批次 42 条有效岗位，回填 `publish_date=2026-08-15`、`province=江苏省`，并补 Java/SQL/Git 标准标签映射以形成技能共现；`adjustment_window` 预置一条窗口 |
| 账号 | `e2e_leader/E2eLeader123`（专业负责人，具备“建议审阅确认”权限点） |

后端定向测试（本轮变更范围）：

```powershell
cd backend
mvn -q -pl data-service -am "-Dtest=SuggestionListControllerTest,SuggestionControllerTest,InsightToSuggestionTest,SuggestionAdoptServiceTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
```

前端全量测试：

```powershell
cd frontend
npm run test
```

E2E（真实全栈，默认跳过）：

```powershell
$env:E2E_ENABLED="1"; $env:E2E_BASE_URL="http://localhost:5173"
$env:E2E_ACCOUNT="<专业负责人账号>"; $env:E2E_PASSWORD="<密码>"
npx playwright test e2e/m6-suggestion-analysis.spec.ts
```

2026-12-01 真实全栈 E2E（逐条执行）：

```powershell
$env:E2E_ENABLED='1'; $env:E2E_BASE_URL='http://localhost:5173'
$env:E2E_ACCOUNT='e2e_leader'; $env:E2E_PASSWORD='E2eLeader123'
npx playwright test e2e/m6-suggestion-analysis.spec.ts -g "M6-01" --reporter=line
```

本轮执行结果：
- 后端全量：data-service、ai-service `mvn test` 均通过（0 失败）；新增 `SuggestionResultConsumerTest`（4 例）、`SuggestionResultServiceTest`（3 例）。
- 前端相关单测：`src/stores/import.test.ts`（4 例）、`src/views/SuggestionsView.test.ts`（9 例）通过。
- Playwright（2026-12-01）：**M6-01 PASS（5.9s）、M6-02 PASS（4.4s）、M6-03 PASS（2.8s）**，3/3 通过。

## 1.1 本轮补充的实现（打通 suggestion 异步链路）

| 位置 | 内容 |
| --- | --- |
| `ai-service/config/SuggestionTaskConsumerConfig` | 订阅 `suggestion-task`，调用 `SuggestionConsumer`，失败显式重投 |
| `data-service/mq/SuggestionResultConsumer` | 消费 `suggestion-result`，落库建议并驱动任务进度 COMPLETED/FAILED，失败显式暴露 |
| `data-service/service/SuggestionResultService` | 中文类型/状态归一为编码、证据/置信度/数据标签保留，整批事务写入 |
| `data-service/config/SuggestionResultConsumerConfig` | `suggestion-result` 消费者装配（`rocketmq.name-server` 条件） |

> E2E 首次执行暴露两处问题并已修正：① M6-01 采纳后原 locator 命中下一条待确认项，改为按 `ADJ-*` 编号定位同一卡片；② 缺少 suggestion-task/result 消费者装配导致任务长期 PENDING，已按上表补齐。

## 2. AC 回归结论

| AC | 需求 | 结论 | 证据 |
| --- | --- | --- | --- |
| AC-24 | REQ-19 生成建议（目标体系/依据周期/范围/补充说明；生成前可见预计条数、耗时、样本量） | PASS | 后端 `SuggestionPreCheckServiceTest`、`SuggestionGenerateServiceTest`、`SuggestionTaskStoreTest`、`SuggestionControllerTest`；前端 `api/suggestions.test.ts`（预估/发起/进度）、`stores/suggestion.test.ts`（轮询完成/失败/超时）、`SuggestionsView.test.ts`「AC-24 生成向导/手动生成」；E2E M6-01 PASS |
| AC-25 | REQ-20 建议条目字段（编号/类型/优先级/标题/描述/依据说明；编号与状态系统生成，标签/置信度可选） | PASS | 后端 `SuggestionListServiceTest`、`SuggestionListControllerTest`、`InsightSuggestionServiceTest`；前端 `SuggestionsView.test.ts` 条目展示编号/类型/状态/责任单位/目标年级/影响范围；E2E M6-01 PASS（`SuggestionResultConsumerTest`/`SuggestionResultServiceTest` 覆盖落库） |
| AC-26 | REQ-21 采纳仅改状态（INV-05），未采纳仅归档 | PASS | 后端 `SuggestionAdoptServiceTest`、`SuggestionControllerTest`（409/404 分支）；前端 `stores/suggestion.test.ts`（仅该条状态变化、409 保留原状态）、`SuggestionsView.test.ts`「AC-26 逐条采纳/其他角色只读」；E2E M6-01 PASS（采纳后仍停留 `/suggestions`） |
| AC-40 | REQ-32/33/39 看板入口跳转分析页并展示对应明细 | PASS | 后端 `AnalysisKpiControllerTest`；前端 `stores/analysis.test.ts`「AC-40 看板下钻入口解析」、`AnalysisView.test.ts`「AC-40 带参落位」；E2E M6-02 PASS |
| AC-41 | REQ-39 4 张 KPI 与 Tab 按筛选联动、重置恢复默认、微型折线按周期粒度 | PASS | 后端 `AnalysisKpiServiceTest`；前端 `api/analysis.test.ts`、`stores/analysis.test.ts`（筛选/重置/KPI 与 Tab 联动/缺失显式）、`AnalysisView.test.ts`「AC-41 4 张 KPI 卡/四 Tab」；E2E M6-02 PASS |
| AC-42 | REQ-41 岗位需求结构（组合图、城市 TOP6、明细含平均月薪与紧缺指数、阈值筛选与双向/下钻） | PASS | 后端 `JobStructureServiceTest`、`JobStructureControllerTest`；前端 `api/analysis.test.ts`（下钻参数）、`stores/analysis.test.ts`（阈值与岗位/技能条件）、`AnalysisView.test.ts`「AC-42 阈值筛选与下钻/紧缺指数展示」；E2E M6-02 PASS |
| AC-43 | REQ-42 技能热度趋势（折线、升降统计、明细含课程覆盖率与更新提示） | PASS | 后端 `SkillTrendServiceTest`、`SkillTrendControllerTest`；前端 `AnalysisView.test.ts`「AC-43 缺失值显式」、`stores/analysis.test.ts` Tab 加载；E2E M6-02 PASS |
| AC-44 | REQ-43 技能-岗位关联（0-1 矩阵、关联洞察、能力组合含层级与建设建议） | PASS | 后端 `SkillJobMatrixServiceTest`、`SkillJobMatrixControllerTest`；前端 `AnalysisView.test.ts`「AC-44/45 矩阵与能力组合」；E2E M6-02 PASS |
| AC-45 | REQ-44 关联洞察转课程建议并进入清单 | PASS | 后端 `InsightSuggestionServiceTest`、`InsightToSuggestionTest`；前端 `api/analysis.test.ts`（路径编码）、`stores/analysis.test.ts`（失败显式）、`AnalysisView.test.ts`「AC-44/45 转建议成功与失败」；E2E M6-02 PASS（洞察转建议返回 `ADJ-*`） |
| AC-46 | REQ-45/46 导出分析集/岗位明细/技能清单；分析引擎信息可见 | PASS | 后端 `AnalysisExportServiceTest`、`AnalysisExportControllerTest`；前端 `api/analysis.test.ts`（导出文件流/引擎信息 null）、`AnalysisView.test.ts`「AC-46 导出与引擎信息」；E2E M6-02 PASS（下载文件名含 `analysis-JOB_DETAILS`） |
| AC-47 | REQ-47 清单统计卡与类型 Tab、状态一致、加载全部 | PASS | 后端 `SuggestionListServiceTest`、`SuggestionListControllerTest`；前端 `stores/suggestion.test.ts`（筛选/重置）、`SuggestionsView.test.ts`「AC-47 统计卡与类型 Tab」；E2E M6-01 PASS |
| AC-48 | REQ-48 查看依据（依据说明/数据依据/标签与置信度如补充/跳转完整分析） | PASS | 后端 `SuggestionEvidenceServiceTest`、`SuggestionEvidenceControllerTest`；前端 `api/suggestions.test.ts`、`SuggestionsView.test.ts`「AC-48 查看依据/跳转分析」；E2E M6-01 PASS |
| AC-49 | REQ-49 调整窗口与多级评审进度（展示性，C-11） | PASS | 后端 `AdjustmentWindowServiceTest`、`AdjustmentWindowTest`；前端 `SuggestionsView.test.ts`「AC-49 窗口与评审进度」；E2E M6-03 PASS |
| AC-50 | REQ-50 影响评估数量与对齐度；“查看汇总”跳转报告与成果 | PARTIAL | 后端 `SuggestionImpactServiceTest`、`SuggestionImpactTest`；前端 `SuggestionsView.test.ts`「AC-50 影响评估/无数据/查看汇总」；E2E M6-03 PASS（课程数可见、学生/教师显式“无数据”、汇总跳转 `/reports`）。课程数/资源数/技能点对齐度/资源完备度与 `/reports` 跳转满足；**覆盖学生数、参与教师数无数据模型来源**，按 plan v3.33 返回 `null` 并显式“无数据”（不伪造），属已记录偏差 |
| AC-98 | REQ-72 需求预测（下一季度/下一年、趋势方向、增长提示、MAPE≤20%、数据不足显式、模型版本与生成时间） | PASS | 后端预测服务测试（T304~T307）；前端 `components/analysis/PredictionPanel.test.ts`（6 例）；`AnalysisView.test.ts` 第 4 Tab 挂载 `PredictionPanel`；E2E M6-02 PASS |

## 3. 关键口径核对

| 项 | 口径 | 本次证据 |
| --- | --- | --- |
| 采纳仅改状态（INV-05） | `adjustment_suggestion.status` PENDING→CONFIRMED + 版本递增，不写课程库 | 后端 `SuggestionAdoptServiceTest`；前端 store 仅替换该条；E2E M6-01 前后仍停留 `/suggestions` |
| 并发/非待确认 | 409 显式，不静默覆盖 | 后端 `SuggestionControllerTest`；前端 `stores/suggestion.test.ts` 保留原状态与 traceId |
| 生成样本不足（UH-12） | 有效职位样本 0 显式 400“无可分析数据” | 后端 `SuggestionPreCheckServiceTest` / `SuggestionGenerateServiceTest`；前端 `stores/suggestion.test.ts` 错误映射 |
| 进度与失败（NFR-04） | PENDING/RUNNING/COMPLETED/FAILED 显式；失败不伪造完成 | 后端 `SuggestionTaskStoreTest`；前端 store 轮询用例（完成/失败/超时） |
| 关联洞察转建议（AC-45） | 洞察编号解析、无数据显式 400、生成 SKILL_POINT 建议 | 后端 `InsightSuggestionServiceTest`（8 例）；前端转建议成功/失败用例 |
| 分析缺失值 | 百分比缺失“无法计算”、数量缺失“无数据”，不伪造 0 | 前端 `api/analysis.test.ts`、`AnalysisView.test.ts`；`percentText/countText` 断言 |
| 建议条目 id（v3.40.0） | 清单/采纳/洞察转建议统一返回 `id`，供前端采纳定位 | 后端 `SuggestionListControllerTest`、`SuggestionControllerTest`、`InsightToSuggestionTest` 的 `$.data.id` 断言 |

## 4. 遗留与后续

1. AC-50 覆盖学生数/参与教师数需在课程侧补充学生选课与教师任课数据模型后方可计算；当前按显式 `null` 展示，已记录偏差。
2. E2E 三条用例已于 2026-12-01 在完整全栈环境通过；重跑前需清理 `adjustment_suggestion` 与 `mq:idempotent:suggestion-*`，否则同日 `ADJ-*` 编号冲突会显式失败。
3. M6-02 依赖“标准标签映射形成技能共现”；本轮通过补 Java/SQL/Git 映射构造，正式环境需由标签映射治理流程保证。

## 5. 变更记录

| 日期 | 变更 | 结论 |
| --- | --- | --- |
| 2026-11-30 | 单测/契约测试回归，E2E 未执行 | 14 PASS / 1 PARTIAL |
| 2026-12-01 | 补齐 suggestion-task/result 消费者；真实全栈执行 M6-01/02/03 | **E2E 3/3 PASS**；AC-50 仍 PARTIAL（无学生/教师数据模型） |
