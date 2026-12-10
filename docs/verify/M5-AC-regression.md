# M5 课程服务 AC 回归记录（T204）

- 执行日期：2026-11-30（首轮）、2026-12-01（夹具重建后复跑）、2026-12-01（范围拉回后复跑）
- 覆盖范围：M5 课程服务（REQ-16~18、REQ-52~54，含 2026-12-01 拉回的大纲导出与生成更新建议）
- 依据：`spec.md` v2.24.0（REQ-16~18/52~54、AC-21~23/52~54、ASM-16、OPEN-07）；`plan.md` v3.25.1；`tasks.md` T188~T204
- 结论：**6 条 AC 全部通过**；课程大纲预览与导出、"生成更新建议"已于 2026-12-01 用户裁决拉回并实现（T315~T321，见 §4.1）。

> **2026-12-04 状态**：本文为历史回归记录（2026-12-01）。当前课程页已改为右上角“预览大纲”弹窗，并补充单课程 PDF/Excel 导出；`e2e/m5-courses.spec.ts` 选择器已同步，但本轮未重跑 E2E，待后续统一执行全量 E2E 复验。
>
> **2026-12-07 状态**：新增页面可见“重建更新提示”入口（调用既有 `POST /course-updates/prompts/rebuild`），E2E 改为点击 UI，不再在测试内直调接口；分组门禁 M5-01 通过。

## 1. 执行环境与命令

| 项 | 值 |
| --- | --- |
| 数据库 | MySQL 8 本机，`user_db` / `data_db` / `curriculum_db` 已初始化 |
| 中间件 | Redis、RocketMQ（127.0.0.1:9876）、Nacos（localhost:8848） |
| 服务 | gateway 8080、user-service 8081、data-service 8083、curriculum-service 8084、前端 http://localhost:5173 |
| 账号 | 开发环境 E2E 账号 `e2e_analyst / 123456`（DATA_ANALYST，可访问 /courses） |
| 数据夹具 | `data_db` 临时最小夹具：3 条岗位（本期 2 条 2026-08-15 / 上期 1 条 2025-08-15）+ 标签 `E2ECovered`、`E2EGrow`（各本期 2 / 上期 1 → 增长率 100.0%）；执行后已还原原 42 条岗位样本 |

后端单元与契约测试：

```powershell
cd backend
mvn -q -pl curriculum-service -am test
mvn -q -pl data-service -am test "-Dtest=IndustryTagHeatServiceTest,InternalTagControllerTest"
```

前端组件与页面测试：

```powershell
cd frontend
npx vitest run
```

端到端冒烟（Playwright，真实全栈）：

```powershell
$env:E2E_ENABLED="1"; $env:E2E_BASE_URL="http://localhost:5173"
$env:E2E_ACCOUNT="e2e_analyst"; $env:E2E_PASSWORD="123456"
npx playwright test e2e/m5-courses.spec.ts
```

## 2. AC 回归结论

| AC | 需求 | 结论 | 证据 |
| --- | --- | --- | --- |
| AC-21 | REQ-16 课程体系新建（空目录+版本变更记录，可按学年+版本切换） | PASS | 单测 `CourseSystemServiceTest`（5 例）+ 契约 `CourseSystemControllerTest`（3 例）；页面 `CoursesView.test.ts`「AC-21 体系切换」；E2E 新建 `E2E软件工程-*`/`2026-2027`/`E2E-V1` 后自动切换为当前体系 |
| AC-22 | REQ-17 课程新建/维护直接生效、变更记录、目录分组、名称/编码搜索；大纲预览与 PDF/Excel 导出（单课程/整体系） | PASS | 单测 `CourseServiceTest`（8 例）+ 契约 `CourseControllerTest`（2 例）；导出 `SyllabusExportServiceTest`（6 例，PDF/Excel×单课程/整体系、非法格式 400、不存在 404、Excel 回读）；页面测试「AC-22 大纲预览与导出」；E2E 预览含教学单元，三次下载文件名 `.pdf`/`.xlsx`/`.pdf` 均命中 |
| AC-23 | REQ-18 知识技能点维护（编码/名称必填、布鲁姆层级、多标签关联、即刻入知识图谱） | PASS | 单测 `SkillPointServiceTest`（8 例）+ 契约 `SkillPointControllerTest`（2 例）；页面测试「AC-23 技能点关联多标签」；E2E 新建 `E2E-SP-*` 关联 1 个产业标签，保存后技能点列表可见 |
| AC-52 | REQ-52 概览指标（课程总数及分类、技能点数、待更新/高优先级）与知识图谱覆盖率一致 | PASS | 单测 `CourseOverviewServiceTest`（4 例）；页面测试「AC-52 概览指标与覆盖率」；E2E 概览课程总数=1、技能点=1、覆盖率显示 `50.0%`（覆盖 1/2 产业标签） |
| AC-53 | REQ-53 “同步产业技能标签”后同步生效 | PASS | 单测 `IndustryTagSyncServiceTest`（5 例）；契约 `CourseUpdateControllerTest`；E2E 点击同步后技能点表单出现产业标签候选 |
| AC-54 | REQ-54 更新提示（增长率、课程覆盖情况、具体更新建议）+ 待更新/高优先级标记；按提示生成课程内容类建议 | PASS | 单测 `UpdatePromptServiceTest`（6 例）+ 转建议 `CourseUpdateSuggestionServiceTest`（data 5 例 / curriculum 4 例）；页面测试「AC-54 生成建议回显编号」；E2E 提示列表可见，`E2ECovered` 行显示“课程补强/待更新/高优先级”，点击生成后回显 `ADJ-20261201-005` |

## 3. 关键口径核对

| 项 | 口径 | 本次证据 |
| --- | --- | --- |
| 知识图谱覆盖率（OPEN-07） | 被技能点关联的产业标签去重数 ÷ 产业标签总数；分母 0 显式不可计算 | E2E：1/2 = `50.0%`；单测覆盖分母 0 → `null` |
| 技能增长率 | 滚动 12 个月同比；上期 0 → `null`；保留 1 位小数 | 单测 `IndustryTagHeatServiceTest`；E2E 标签 100.0% |
| 六状态与高优先级（ASM-16） | 未覆盖且增长>0→优先新增（高）；未覆盖≤0→建议增补；已覆盖>0→课程补强（高）；已覆盖=0→基本匹配；已覆盖<0→覆盖充分；不可计算→维持现状 | E2E 落库快照：`E2ECovered`=课程补强（待更新+高）、`E2EGrow`=优先新增（待更新+高） |
| 标签同步幂等 | `(tag_kind, source_tag_ref)` upsert，重复同步不新增 | `IndustryTagSyncServiceTest` + 真实接口重复调用 `{synced:2,total:2}` |
| tag-changed 消费 | 合并链重指向保留标签、修改刷新副本、业务键幂等 | `TagChangedConsumerTest`（7 例） |
| 课程附件（GAP-07） | 仅课程大纲/教学单元文档等课程附件，项目资源下载不实现 | `CourseAttachmentServiceTest`（6 例）+ `CourseAttachmentControllerTest`（4 例）；控制器无项目资源路由 |

## 4. E2E 执行证据（2026-12-01 复跑）

Playwright 结果：`1 passed (7.1s)`（用例耗时 5.1s），用例 `M5-01 课程体系→课程→技能点关联→概览→同步标签→更新提示`。
首轮 2026-11-30 结果 `1 passed (6.6s)`，与本次结论一致。

数据库快照（2026-12-01 复跑，执行后、清理前）：

```text
course_system: id=4, major_name=E2E软件工程-1796119492289, academic_year=2026-2027, version_no=E2E-V1
course:        id=4, course_name=E2E 数据结构, catalog=CORE, syllabus_units=1
skill_point:   E2E-SP-1796119492289, point_name=掌握线性表, bloom_level=APPLY, 关联标签数=1
tag_sync:      INDUSTRY E2ECovered(技能)、E2EGrow(技能)
update_hint:   E2ECovered  100.00  课程补强  pending=1 high=1
               E2EGrow     100.00  优先新增  pending=1 high=1
```

夹具重建方式：执行前将 `data_db.job_record` / `job_tag` 备份至本机临时目录，替换为最小夹具；
执行后已清空课程库 E2E 体系/课程/技能点、`tag_sync` INDUSTRY 副本与 `update_hint`，并还原原 42 条岗位、264 条岗位标签样本。

### 4.1 范围拉回后复跑（2026-12-01 T315~T321）

Playwright 结果：`1 passed (11.8s)`（用例耗时 10.0s）。用例在原有链路上新增：
大纲预览（含“线性表”单元）→ 单课程 PDF/Excel 下载与整体系 PDF 下载（`suggestedFilename` 断言）→ 更新提示生成建议（回显 `ADJ-*`）。

```text
course_system: id=5, major_name=E2E软件工程-1796120910982, academic_year=2026-2027, version_no=E2E-V1
course:        id=5, course_name=E2E 数据结构, catalog=CORE, syllabus_units=1
skill_point:   E2E-SP-1796120910982, point_name=掌握线性表, bloom_level=APPLY, 关联标签数=1
tag_sync:      INDUSTRY E2ECovered(技能)、E2EGrow(技能)
update_hint:   E2ECovered  100.00  课程补强  pending=1 high=1
               E2EGrow     100.00  优先新增  pending=1 high=1
suggestion:    ADJ-20261201-005  COURSE_CONTENT  高  COURSE_UPDATE  PENDING
               evidence=课程更新提示：E2ECovered（课程覆盖：课程补强，增长率 100.0%）
```

执行后已删除 E2E 课程体系/课程/技能点、`tag_sync` INDUSTRY、`update_hint` 与本条 `COURSE_UPDATE` 建议，还原 `data_db` 原样本。

## 5. 范围边界与遗留

- 课程大纲预览与 PDF/Excel 导出（单课程/整体系）已于 2026-12-01 拉回实现（spec v2.25.0 / plan v3.42.0，T315~T316）。
- 更新提示“生成更新建议”已于 2026-12-01 拉回实现（REQ-54，T317~T318）：生成 `COURSE_CONTENT` 建议进入建议清单，不修改课程数据（INV-05）；不支持同标签幂等去重，重复点击生成多条。
- 课程体系概览的“覆盖方向/最近更新/本版新增”因数据模型暂无字段显式返回 `null`（方案 A，经用户裁决），页面显示“未提供/无法计算”，不伪造数据。
- 开发库保留 E2E 账号 `e2e_analyst`（DATA_ANALYST）用于复跑；2026-12-01 两次复跑产生的课程体系/课程/技能点、`tag_sync` 产业副本、`update_hint` 与 `COURSE_UPDATE` 建议均已清理，`data_db` 岗位与标签已还原为原样本。
