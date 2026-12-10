# E2E 稳定性与发布门禁优化执行报告

- 报告日期：2026-12-07
- 执行代理：E2E 稳定性与发布门禁优化代理
- 项目根目录：`d:\AI_Coding\forcast_system`
- 事实来源：`logs/e2e-run/20261207-092240`（原始 29/29 + 19 次失败尝试）、仓库代码、`docs/verify/*`
- 约束：未修改任何业务代码；未提交；未删除历史日志；未清生产数据；模型桩为默认

---

## 1. 结论摘要

| 问题 | 结论 |
| --- | --- |
| 是否已具备“干净基线一次全量 E2E”？ | **是（通过分组门禁）**：`scripts/e2e-gate.ps1` 一条命令，15 组、29/29 首次通过、0 重试、0 失败 |
| 是否已具备“单库一次 `npm run e2e` 全量”？ | **否**：M2/M3/M4/M5/M6 对 `data_db` 初始状态要求互相冲突，单库串跑不可复现 |
| 是否已具备“可门禁”？ | **是**：门禁返回非 0 即失败，保留 HTML/trace/截图/日志，结束恢复数据库 |
| 是否已接入 CI？ | **否**（P1，未执行；需先确定 CI 全栈运行方式） |
| 业务缺陷是否修复？ | **是（方案 A）**：结果面板自动刷新、M5 可见 rebuild 入口、M6 同日编号幂等；单测与 E2E 均通过 |

---

## 2. 阶段 0：审计结论

### 2.1 报告事实核对

| 核对项 | 你所述 | 仓库实测 | 结论 |
| --- | --- | --- | --- |
| spec 数量 | 8 | 8 个文件 | 一致 |
| 用例数 | 29 | 29 | 一致 |
| 失败尝试 | 19 | 19（见下表） | 一致 |
| 测试侧改动 | 4 spec + model-stub + 2 xlsx | 7 个文件 | 一致 |

失败尝试明细：M2-01 5 次、M2-03 2 次、M3-01 3 次、M3-02 1 次、M5-01 4 次、M6-01 3 次、M6-02 1 次，合计 19。

> 说明：你提供的 `<报告路径>` 为占位符，仓库内无同名报告文件；本报告以运行日志与 `docs/verify` 为准。若有另一份报告，请补充路径。

### 2.2 关键缺口

1. **单库全量冲突**：M2 需干净库、M4/M6 需已有数据、M5 只允许两个产业标签。
2. **无全局 setup/teardown**：清理脚本只散落在未版本化的 `logs/e2e-run/*/clean-m2.ps1`。
3. **M3-03 污染**：合并标准标签会破坏共享字典（当前库已存在 `E2E-JAVA`/`E2E-TAG-*` 残留）。
4. **M6 同日编号冲突**：重试即触发 `Duplicate entry 'ADJ-*'`。
5. **E2E 未接入 CI**：`.gitlab-ci.yml` 仅前端与后端编译。
6. **角色不匹配**：`SYS_ADMIN` 无标签维护/建议审阅权限，M3/M6 不能用 admin。
7. **AC-55/AC-83/AC-88 无 E2E 断言**（已在 `M2-AC-regression.md` 登记）。

---

## 3. 已完成项（P0）

| ID | 完成内容 | 修改文件 | diff 摘要 |
| --- | --- | --- | --- |
| P0-1 | 测试侧变更说明（可评审稿） | `docs/verify/e2e-change-notes.md` | 新增；逐文件说明 4 spec + model-stub + 2 xlsx，未提交 |
| P0-2 | 全局 setup/teardown、分组清理、M5/M6 夹具 | `e2e/support/global-setup.ts`、`e2e/support/global-teardown.ts`、`e2e/support/sql/*.sql` | 新增；按 `E2E_GROUP` 执行；破坏性操作需 `E2E_ALLOW_DESTRUCTIVE=1` |
| P0-3 | M3-03 标签污染隔离 | `global-setup.ts` / `global-teardown.ts` | 快照并恢复 `std_skill_tag`、`tag_change_log`、`adjustment_suggestion`；恢复后校验计数一致 |
| P0-4 | 报告口径定义 | `docs/verify/e2e-runbook.md` §7 | 明确用例数、执行次数、失败尝试、重试、稳定失败、环境阻塞 |
| P0-5 | E2E 运行手册 | `docs/verify/e2e-runbook.md` | 新增；端口/账号/依赖/数据准备/恢复/桩切换/校验命令 |
| P0-业务方案 | 3 个业务缺陷最小修复方案 | `docs/verify/e2e-p0-business-plans.md` | 新增；M6 幂等、M5 rebuild、结果面板自动刷新；未改码 |
| P0-门禁 | 分组门禁编排 | `scripts/e2e-gate.ps1` | 新增；备份→分组执行→恢复；15 组；按角色分账号；默认 0 重试 |
| P0-配置 | Playwright 接入全局钩子 | `playwright.config.ts` | 增加 `globalSetup`/`globalTeardown`、`E2E_RETRIES`、HTML 报告、`outputDir` |

### 3.1 分组设计（15 组）

| 分组 | 用例 | 账号 | 夹具 |
| --- | --- | --- | --- |
| m1 | 4 | admin / superadmin | 恢复基线 |
| m2-01~07 | 各 1 | admin | 清导入批次 + 打标幂等键 |
| m2-parse | 3 | admin | 同上 |
| m2-ac99 | 1 | admin | 同上 |
| m3-01 | 1 | e2e_analyst | 清导入批次 + 打标幂等键 |
| m3-02..06 | 5 | e2e_analyst | 恢复基线 + 打标幂等键 |
| m4 | 4 | admin | 恢复基线 |
| m5 | 1 | admin | `m5-minimal-fixture.sql` |
| m6 | 3 | e2e_leader | `m6-q3-fixture.sql` + 清建议 |

> 分组原因：M2 在同一进程内累积任务会被串行队列挡住（实测 M2-03 新任务停在“待处理”），必须逐条执行并清理。

### 3.2 基线执行中发现并修复的问题

| 问题 | 现象 | 修复 |
| --- | --- | --- |
| teardown 缺默认库 | `ERROR 1046 No database selected` | SQL 首行加 `USE data_db;` |
| M2 任务累积 | M2-03 轮询 180s 仍“待处理” | M2 每用例独立分组并清库 |
| 角色不匹配 | M3 标签列表为空、M6 无采纳按钮 | M3 用 `e2e_analyst`、M6 用 `e2e_leader` |
| M6 重试重复编号 | `Duplicate entry 'ADJ-20261207-001'` | 门禁默认 `E2E_RETRIES=0`；业务幂等方案待确认 |
| PowerShell 编码 | 无 BOM 中文脚本解析失败 | 门禁脚本保存为 UTF-8 BOM |

---

## 4. 验证命令与结果

| 验证 | 命令 | 结果 |
| --- | --- | --- |
| 用例收集 | `npx playwright test --list` | 8 文件 / 29 用例 |
| 未启用显式跳过 | `npx playwright test e2e/m1-smoke.spec.ts` | 4 skipped，exit 0（不记为通过） |
| M6 夹具 | 执行 `m6-q3-fixture.sql` 后清理 | 12 岗位 / 36 标签 / 36 映射；清理后 0 |
| 标签快照恢复 | 快照→恢复→计数比较 | 三项差值均为 0 |
| **完整门禁** | `powershell -ExecutionPolicy Bypass -File scripts/e2e-gate.ps1 -StartStack` | **15 组 / 29 用例全部通过，0 重试，0 失败** |
| 恢复校验 | 查询 `data_db`/`ai_db` | `jobs=469`、`e2e-stub=0`、`e2e_bak_*=0`、`E2E-M6=0` |

最终基线产物：`logs/e2e-run/20261207-111247/summary.md`（每组含 `html-report`、`artifacts`、`run.log`）。

---

## 5. 新增/修改路径

### 新增
- `scripts/e2e-gate.ps1`
- `e2e/support/global-setup.ts`
- `e2e/support/global-teardown.ts`
- `e2e/support/sql/clean-import.sql`
- `e2e/support/sql/m5-minimal-fixture.sql`
- `e2e/support/sql/m6-q3-fixture.sql`
- `docs/verify/e2e-change-notes.md`
- `docs/verify/e2e-runbook.md`
- `docs/verify/e2e-p0-business-plans.md`
- `docs/verify/e2e-optimization-report.md`（本文件）

### 修改
- `playwright.config.ts`（全局钩子、重试、HTML 报告、输出目录）

### 修改（P0 业务代码，2026-12-07）
- `frontend/src/views/import/ImportResultPanel.vue`（打标完成后自动刷新 + 超时提示）
- `frontend/src/views/import/ImportResultPanel.test.ts`（新增 2 例）
- `frontend/src/views/CoursesView.vue`（新增“重建更新提示”入口）
- `frontend/src/views/CoursesView.test.ts`（新增 2 例）
- `frontend/src/stores/course.ts`（`rebuildPrompts` 动作）
- `frontend/src/api/courses.ts`（`rebuildUpdatePrompts`）
- `backend/data-service/.../SuggestionMapper.java`（`findByCode`/`updateContent`/`maxCodeSuffix`）
- `backend/data-service/.../SuggestionResultService.java`（同编号幂等更新）
- `backend/data-service/.../CourseUpdateSuggestionService.java`、`InsightSuggestionService.java`（按最大序号取号）
- 对应 4 个后端测试类

### 未修改
- `.gitlab-ci.yml`（P1）
- 历史日志与备份

---

## 6. 未完成项与需确认项

### 6.1 未完成（按阶段）

| 阶段 | 事项 | 原因 |
| --- | --- | --- |
| P1 | E2E 接入 CI | 需确定 CI 全栈运行方式（自托管 Runner / compose / 独立环境） |
| P1 | 统一等待策略、消除 M3-04 类竞态 | 需先完成结果面板自动刷新（P0-B3） |
| P1 | AC-55/AC-83/AC-88 断言或降级登记 | AC-83 需 VO 暴露队列优先级；AC-88 需审计汇聚查询 |
| P1 | flaky 统计（失败分类/重试率/稳定失败） | 已定义口径，尚未在门禁汇总中自动计算 |
| P2 | 夹具生成器与版本化 | 当前 xlsx 仍为二进制 |
| P2 | 测试分层（阈值/解析/幂等下沉） | 范围较大，需单独立项 |
| P2 | 模型桩/真实模型环境变量切换 | 当前由门禁脚本插入临时模型行，尚未产品化配置中心 |

### 6.2 需确认

1. **P0-B1**：M6 编号幂等采用方案 A（幂等键复用）还是方案 B（序列重试）？若 A，是否允许新增列/索引并同步 `db-design.md`。
2. **P0-B2**：M5 采用可见“重建更新提示”按钮（A）还是同步后自动 rebuild（B）。
3. **P0-B3**：结果面板采用轮询自动刷新（A）还是 SSE（B）；轮询上限建议 180s。
4. **P1 CI**：CI 是否具备自托管 Runner 跑全栈，或接受 compose 启动 5 个 JVM + 前端；否则 E2E 只能作为本地发布门禁。
5. **提交**：测试侧与门禁脚本是否现在提交（我未提交）。

---

## 7. 风险与回滚

| 风险 | 说明 | 回滚/缓解 |
| --- | --- | --- |
| 门禁会恢复数据库 | 仅用于开发/验收库，禁止指向生产 | 使用前确认 `E2E_MYSQL_*` 指向本地；备份在 `logs/e2e-run/<stamp>/backup` |
| 强制终止可能跳过 teardown | 实测一次强停后需手工恢复 | 用 `logs/e2e-run/<stamp>/backup/*.sql` 恢复；重跑前确认无 `e2e_bak_*` |
| M5/M2 夹具具破坏性 | 会清岗位/课程数据 | 仅 `E2E_ALLOW_DESTRUCTIVE=1` 且门禁已备份后执行 |
| M6 同日编号冲突 | 重试会重复编号 | 门禁对 m6 保持 0 重试；待 P0-B1 修复后放开 |
| 角色账号缺失 | `e2e_analyst`/`e2e_leader` 不存在则失败 | 先按运行手册创建账号 |
| 模型桩临时行残留 | 强停可能残留 `e2e-stub` | 恢复 `ai_db` 备份或删除该行 |
| 测试侧改动未提交 | 工作区仍有大量无关改动 | 评审后仅提交本报告列出的测试侧/门禁文件 |

---

## 8. 建议下一步

1. 确认并实施 P0-B3（结果面板自动刷新）→ P0-B2（M5 rebuild 入口）→ P0-B1（M6 幂等），每项先补失败测试。
2. P1：在具备全栈的 Runner 上接入 `scripts/e2e-gate.ps1`，上传 `html-report`/`artifacts`/`summary.md`；补 flaky 统计。
3. P1：AC-55/AC-83/AC-88 要么补断言，要么在文档中明确降级到 API/集成测试并登记原因。
4. P2：夹具生成器、测试分层、模型配置环境变量化。
5. 评审并提交本报告的测试侧/脚本/文档改动；业务代码改动待方案确认后单独提交。

---

## 9. 最终判定

- **可复现**：是。`scripts/e2e-gate.ps1` 一条命令，29/29 首次通过，0 重试。
- **可门禁**：是。任一分组失败即非 0；产物完整；结束恢复数据库。
- **可隔离**：是。分组夹具 + 备份恢复 + 标签快照恢复 + 临时桩模型清理。
- **“单库一次 `npm run e2e` 全量”**：仍不具备，且不建议追求；应以分组门禁作为发布门禁。

---

## 10. P0 业务缺陷修复执行结果（2026-12-07）

### 10.1 结果面板自动刷新（P0-B3，方案 A）
- 实现：`ImportResultPanel.vue` 在 `tagNormalizationRate` 为“标注进行中”时每 3s 轮询结果，完成后自动刷新；超过 180s 停止并显示“请稍后手动刷新或切换分页”；组件卸载清理定时器。
- 测试：`ImportResultPanel.test.ts` 新增 2 例（自动刷新成功、超时提示且不无限轮询），7/7 通过。
- E2E：`m2-import.spec.ts`/`m3-tagging.spec.ts` 移除手动分页规避，M2-03 10.5s、M3-01 16.0s 通过。

### 10.2 M5 可见 rebuild 入口（P0-B2，方案 A）
- 实现：`CoursesView.vue` 新增 `courses-rebuild-prompts` 按钮，调用既有 `POST /course-updates/prompts/rebuild`；成功后刷新提示与概览，失败经 store `error` 显式展示。
- 测试：`CoursesView.test.ts` 新增 2 例（成功刷新、失败显式提示），16/16 通过。
- E2E：`m5-courses.spec.ts` 改为点击 UI 入口，不再在测试内直调接口；M5-01 通过。

### 10.3 M6 同日建议编号幂等（P0-B1，方案 A）
- 实现：`SuggestionResultService` 落库前按 `suggestion_code` 查找既有记录；命中则复用编号、仅更新内容，保留人工确认后的 `status`/`version`（INV-05）。`CourseUpdateSuggestionService`/`InsightSuggestionService` 改为按当日最大序号取号，避免空洞导致撞唯一键。
- 测试：`SuggestionResultServiceTest` 4/4、`CourseUpdateSuggestionServiceTest` 5/5、`InsightSuggestionServiceTest` 6/6、`SuggestionExportServiceTest` 5/5 通过。
- E2E：m6 组 3/3 通过；门禁保持 0 重试。

### 10.4 回归结果
- 前端：`typecheck`、`lint`（零警告）、`npm test` **50 文件 / 333 用例通过**。
- 后端：上述定向单测 20 例通过；data-service `compile` 通过。
- E2E：`scripts/e2e-gate.ps1 -StartStack` **15 组 / 29 用例全部通过，0 重试**，产物 `logs/e2e-run/20261207-112728/`。
- 结束后数据恢复：`job_record=469`、`adjustment_suggestion=27`、无 `e2e-stub`/`e2e_bak_*`/`E2E-M6` 残留。

### 10.5 风险与回滚
- 自动刷新为前端轮询，最多 180s；如后端长期未完成，只提示不阻塞。
- M5 rebuild 按钮依赖既有后端接口，无需 DDL。
- M6 幂等未新增列/索引，复用既有唯一键；回滚仅需撤销 3 个服务与 mapper 方法。
- 本次业务代码改动未提交，建议与测试侧/门禁改动分开评审提交。
