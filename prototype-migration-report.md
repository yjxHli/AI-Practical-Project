# 原型迁移报告（prototype-migration-report.md）

> 本文件记录原型 HTML 到既有 Vue 工程的盘点、落点映射、实施与回归结果。
> 2026-12-04 用户裁决后切换为 `执行修改`：已实施 MIG-01（分析页需求预测 Tab）、MIG-02（关键操作复核）、MIG-03（全局栏）。
> 所有结论按 `[已确认] / [观察] / [推断] / [偏好] / [待确认] / [冲突]` 标注证据。

---

## 1. 迁移快照

| 项目 | 内容 | 证据标签 |
| --- | --- | --- |
| 日期 | 2026-12-04 | `[已确认]` |
| 执行模式 | `执行修改` | `[已确认]` |
| 目标范围 | 盘点 11 条原型路由并全部落地为独立路由；2026-12-04 起逐页视觉重构（壳层/看板/分析/建议/课程/导入/质量/报告/系统管理/登录均已完成） | `[已确认]` |
| 原型文件 | `d:\AI_Coding\forcast_system\prototype.html`（885,661 B / 8130 行） | `[观察]` |
| 原型静态资源 | `prototype-assets/vendor/`（SheetJS / jsPDF / html2canvas） | `[观察]` |
| 既有工程 | `d:\AI_Coding\forcast_system\frontend`（Vue 3.5.13、vue-router 4.5、pinia 2.3.1、axios 1.7.9、Vite 5.4.11、Vitest 2.1.8） | `[已确认]` |
| 后端 | `backend/`（gateway/user/ai/data/curriculum + common），本轮未修改 | `[观察]` |
| 治理文件 | `.trae/rules/constitution.md` v3.2、`AGENTS.md` v3.2 | `[已确认]` |
| 权威文档 | `spec.md` v2.59.0；`plan.md` v3.91.0；`tasks.md` v1.7.0（已同步） | `[观察]` |
| 目标视口 | 1440×900 基准；1280×720 补测 | `[已确认]` |
| 迁移与验证状态 | `COMPLETE`（功能迁移与视觉重构完成；前端 51 文件/328 用例、typecheck/lint 通过；M1/M4/T355/T358 E2E 已执行，其余 E2E 待统一执行） | `[观察]` |
| 报告内容状态 | `COMPLETE` | `[已确认]` |
| 报告文件写入状态 | `WRITTEN` | `[已确认]` |

### 1.1 裁决记录（2026-12-04）

| 事项 | 用户裁决 | 执行结果 | 证据标签 |
| --- | --- | --- | --- |
| MIG-02 落点 | `/review` 独立路由（最终） | 已新增复核面板并挂入 `/review` | `[已确认]` |
| MIG-04 采集补录 | 已实现 | 新增 `/collect` 路由，`CollectPanel` 挂载 | `[已确认]` |
| 既有文件追加 | 允许 | `MainLayout.vue`、`AdminView.vue`、`AnalysisView.vue` 仅追加 | `[已确认]` |
| MIG-01 文档冲突 | **修订 spec 为 4 Tab** | `spec.md` 升至 v2.49.0，AC-41 改为 4 Tab；随后实施 MIG-01 | `[已确认]` |
| 复核写验证 | 创建临时账号验证 | 创建 `SEC_ADMIN` 临时账号，真实执行驳回与通过，最终停用 | `[观察]` |
| 全局检索 | 实现后端检索，最终采用 ES 只读索引 | 新增 `spring-boot-starter-data-elasticsearch`、ES 索引 `talent_search` 与全量刷新；前端改为真实接口；`plan.md` 升至 v3.78.0 | `[观察]` |
| 补充验证 | 1280 视口 + Playwright 套件 | 1280 通过；Playwright 套件已执行但多数失败，先记录、待其他事项完成后再处理 | `[观察]` |

### 1.2 当前状态更正（2026-12-04 审计后，取代 §1.1 中已过期裁决）

| 事项 | 旧记录（已过期） | 当前事实 | 证据标签 |
| --- | --- | --- | --- |
| 数据采集与补录 | MIG-04「维持下线，未新增路由」 | 已实现独立路由 `/collect`，`CollectPanel` 挂载 | `[已确认]` |
| 关键操作复核 | MIG-02「挂入 `/admin` 功能区」 | 已拆为独立路由 `/review` | `[已确认]` |
| 参数配置 | MIG-05「维持 `/admin` tab」 | 已拆为独立路由 `/params` | `[已确认]` |
| 系统管理 | `/admin` 6 个 tab | `/admin` 保留账号与角色、技能标签体系、数据源配置、AI 大模型配置与操作日志入口 | `[已确认]` |
| 样式实现 | §5「未引入 Tailwind」 | 已引入 `tailwindcss@3.4.3` + `postcss` + `autoprefixer`，`preflight: true` | `[已确认]` |
| 新兴技能预警 | 早期记录为「裁剪、不引入」 | 本期已实现（REQ-15/AC-19），看板展示最多 4 条预警技能 | `[已确认]` |

---

## 2. 改前基线

| 基线项 | 改前事实 | 证据标签 | 证据位置 | 恢复/回归要求 |
| --- | --- | --- | --- | --- |
| 版本与工作树 | 最近提交 `a5a6dbf`；`spec/plan/tasks/db-design` 已修改未提交；`frontend/` 等为 untracked | `[观察]` | `git status --porcelain` | 本轮未覆盖他人改动 |
| 既有路由 | 登录 + 8 条业务路由 | `[观察]` | `frontend/src/router/index.ts` | 只追加不覆盖 |
| 菜单与权限 | 5 组菜单；`ROUTE_ROLES` 控制可见角色 | `[观察]` | `navigation.ts`、`usePermission.ts` | 新增功能区按权限点显隐 |
| 构建 | 改前未记录；本轮构建成功 | `[观察]` | 构建输出 | 构建不替代浏览器回归 |
| 启动 | 前端 5173；网关 8080；user 8081；ai 8082；data 8083；curriculum 8084 | `[观察]` | 端口探测 | 验证后全部停止 |
| 既有主流程 | 真实登录 `admin/123456` 进入看板 | `[观察]` | 浏览器回归 | — |
| 既有接口连通 | 登录、看板、通知、复核列表读取路径可用 | `[观察]` | 浏览器 + curl | 写路径另见 §8 |
| 浏览器存储 | 验证使用独立上下文，结束清空 | `[观察]` | 验证脚本 | 无残留 |
| 临时数据 | 临时安全管理员账号 `mig_sec_674662`（id=5），最终状态 `DISABLED` | `[观察]` | 账号列表查询 | 保留停用状态，不删除 |

---

## 3. 原型 HTML 盘点

| 原型页面/资源 | 入口/文件 | 可见流程/状态 | Mock/假数据 | 证据标签 |
| --- | --- | --- | --- | --- |
| 登录 SCR-01 | `#/login`，约 L129–L429 | 空提交、错误凭据、停用账号 | 7 个演示账号 | `[观察]` |
| 看板 SCR-02 | `#/dashboard`，L430 起 | 筛选、周期、KPI、图表、导出 | 合成聚合数据 | `[观察]` |
| 分析 SCR-03 | `#/analysis`，L1002 起 | 4 Tab、筛选联动、导出 | 合成数据；预测固定演示 | `[观察]` |
| 建议 SCR-04 | `#/adjustments`，L1297 起 | 生成/依据/采纳/失败态/导出 | 建议清单固定 | `[观察]` |
| 课程 SCR-05 | `#/curriculum`，L1468 起 | 目录切换、技能点、大纲导出 | 课程数据固定 | `[观察]` |
| 导入 SCR-06 | `#/import`，L1718 起 | 五步、≤50MB 本地解析、异常导出 | 打标为步骤演示 | `[观察]` |
| 报告 SCR-16 | `#/reports`，L1949 起 | 在线阅读、PDF、台账、评审 | 报告固定 | `[观察]` |
| 系统管理 SCR-09/10/13/14/15 | `#/admin`，L2143 起 | 账号/权限/数据源/模型/标签/日志 | 配置演示 | `[观察]` |
| 参数 SCR-14 | `#/params`，L2663 起 | 4 项参数、提交复核 | 固定 | `[观察]` |
| 质量 SCR-07 | `#/quality`，L2690 起 | 问题清单、规则、台账 | 6 条固定记录 | `[观察]` |
| 采集 SCR-08 | `#/collect`，L2732 起 | 任务执行、手工补录 | 无真实调度 | `[观察]` |
| 复核 SCR-11 | `#/review`，L2776 起 | 待复核/通过/驳回 | localStorage 演示队列 | `[观察]` |
| 全局壳层 SCR-17 | 全部页面 | Ctrl+K 搜索、通知、角色切换 | 正文扫描与假通知 | `[已确认]` |

脚本与资源：原生 hash 路由；PDF = html2canvas + jsPDF；表格 = SheetJS；演示状态写入 `localStorage`。

---

## 4. 落点映射

### 4.1 页面与组件

| MIG | 来源原型区域 | SCR/FLOW/STATE | 落点 ROUTE | COMP | 复用/新建 | 实施结果 | 证据标签 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| MIG-01 需求预测 Tab | `#/analysis` 预测 Tab | SCR-03 / FLOW-09 / STATE-17 | `/analysis` 第 4 Tab | `PredictionPanel.vue`（复用） | 复用 + 追加挂载 | 已实施 | `[观察]` |
| MIG-02 关键操作复核 | `#/review` | SCR-11 / FLOW-19 / STATE-23 | `/review` 独立路由 | `ApprovalPanel.vue` | 新建 | 已实施 | `[观察]` |
| MIG-03 全局搜索/通知 | 全局壳层 | SCR-17 / FLOW-18 | `/` 顶栏 | `GlobalBar.vue` | 新建 + 后端接口 | 已实施（真实检索） | `[观察]` |
| MIG-04 采集与补录 | `#/collect` | SCR-08 / FLOW-04/05 | `/collect` | `CollectPanel.vue` | 复用 | 已实现 | `[已确认]` |
| MIG-05 参数配置 | `#/params` | SCR-14 / FLOW-16 | `/params` | `ParamPanel.vue` | 复用 | 已实现 | `[已确认]` |
| MIG-06 数据质量 | `#/quality` | SCR-07 / FLOW-06 | `/data-quality` + `/import` | 既有视图 | 复用 | 不迁移 | `[观察]` |
| MIG-07 既有页面 | 其余路由 | 多 | 既有 8 路由 | 既有 | 复用 | 仅回归 | `[观察]` |
| MIG-08 演示态 | 演示账号/角色切换/重置 | — | — | — | 不迁移 | 排除 | `[已确认]` |

### 4.2 既有覆盖对照

| 原型路由 | 既有落点 | 结论 |
| --- | --- | --- |
| `#/login` | `/login` | 已覆盖（JWT） |
| `#/dashboard` | `/dashboard` | 已覆盖 |
| `#/analysis` | `/analysis` | 已覆盖（本轮补第 4 Tab） |
| `#/adjustments` | `/suggestions` | 已覆盖 |
| `#/curriculum` | `/courses` | 已覆盖 |
| `#/import` | `/import` | 已覆盖 |
| `#/quality` | `/data-quality` + `QualityRules` | 已覆盖（拆分呈现） |
| `#/collect` | `/collect` | 已覆盖 |
| `#/reports` | `/reports` | 已覆盖 |
| `#/params` | `/params` | 已覆盖 |
| `#/review` | `/review` | 已覆盖 |
| `#/admin` | `/admin` | 已覆盖（账号/标签/数据源/AI 模型/日志入口） |
| 全局壳层 | `MainLayout` + `GlobalBar` | 本轮补齐 |

---

## 5. 接口映射

| API-MAP | 原型数据线索 | 所属 MIG | 现有接口/封装 | 对接状态 | Mock/缺口边界 | 证据标签 |
| --- | --- | --- | --- | --- | --- | --- |
| API-MAP-01 | 预测值/趋势/MAPE/版本 | MIG-01 | `GET /analysis/prediction`（`api/prediction.ts`） | 已对接；本机外部模型未配置，返回 503 并由界面显式提示 | 无 Mock | `[观察]` |
| API-MAP-02 | 复核列表/通过/驳回 | MIG-02 | `/admin/approvals`（`api/approvals.ts`） | 已对接；列表/驳回/通过均真实调通 | 无 Mock | `[观察]` |
| API-MAP-03 | 全局搜索 | MIG-03 | `GET /global/search`（ES 只读索引 `talent_search`） | 已对接并真实调通（索引 692 文档） | MySQL 为权威源；索引启动与每 5 分钟全量刷新 | `[观察]` |
| API-MAP-04 | 通知 | MIG-03 | `GET /global/notifications`（`api/global.ts`） | 已对接并真实调通 | 无 Mock | `[观察]` |
| API-MAP-05 | 采集/补录 | MIG-04 | `/collect-tasks`、`/records/manual` | 已对接并挂载 `/collect` | 无 Mock | `[观察]` |
| API-MAP-06 | 参数 | MIG-05 | `/admin/params` | 已对接 | 无 | `[观察]` |
| API-MAP-07~15 | 看板/分析/建议/课程/导入/质量/报告/账号/模型/标签/审计/登录 | MIG-07 | 各既有 api 模块 | 已对接 | 无 | `[观察]` |

### 5.1 样式与资源

| 原型视觉/资源 | 现有规范 | 处理方式 | 冲突/风险 |
| --- | --- | --- | --- |
| 蓝白科技风、任意值 Tailwind 类 | `styles/index.css` 变量 + scoped | 新组件 scoped | 已引入 Tailwind（见 §26） |
| 侧栏/顶栏 | `MainLayout.vue` | 复用，仅追加 | 回归全站导航 |
| SheetJS/jsPDF/html2canvas | 后端导出接口 | 不迁移 vendor | 无 |

---

## 6. 修改文件

| 文件 | 修改目的 | 对应 MIG |
| --- | --- | --- |
| `spec.md` | AC-41 改为 4 Tab；版本升至 v2.49.0 并补变更记录 | MIG-01 |
| `frontend/src/api/approvals.ts` | 新增复核 API 封装 | MIG-02 |
| `frontend/src/views/admin/ApprovalPanel.vue` | 新增复核功能区 | MIG-02 |
| `frontend/src/views/admin/ApprovalPanel.test.ts` | 复核测试（含驳回原因必填） | MIG-02 |
| `frontend/src/views/AdminView.vue` | 追加复核 tab 与渲染分支 | MIG-02 |
| `frontend/src/api/global.ts` | 新增通知/同步状态 API | MIG-03 |
| `frontend/src/components/GlobalBar.vue` | 顶栏真实检索与通知 | MIG-03 |
| `frontend/src/components/GlobalBar.test.ts` | 全局栏测试（检索/通知/错误态） | MIG-03 |
| `frontend/src/layouts/MainLayout.vue` | 顶栏追加全局栏 | MIG-03 |
| `frontend/src/views/AnalysisView.vue` | 追加第 4 Tab 与面板引用 | MIG-01 |
| `frontend/src/stores/analysis.ts` | `AnalysisTab` 增加 `prediction` | MIG-01 |
| `frontend/src/components/analysis/PredictionPanel.vue` | 接收并监听分析页共享筛选 | MIG-01 |
| `frontend/src/views/AnalysisView.test.ts` | 断言由 3 Tab 更新为 4 Tab | MIG-01 |
| `plan.md` | 全局检索 ES 只读索引方案；版本升至 v3.78.0 | MIG-03 |
| `backend/data-service/pom.xml` | 新增 `spring-boot-starter-data-elasticsearch` | MIG-03 |
| `backend/.../resources/application.yml` | 新增 `spring.elasticsearch.uris` | MIG-03 |
| `backend/.../DataServiceApplication.java` | 启用定时任务（索引刷新） | MIG-03 |
| `backend/.../controller/GlobalSearchController.java` | 新增 GET `/api/v1/global/search` | MIG-03 |
| `backend/.../service/GlobalSearchService.java` | ES 检索与显式失败 | MIG-03 |
| `backend/.../service/SearchIndexService.java` | 启动 + 5 分钟全量刷新 ES 索引 | MIG-03 |
| `backend/.../mapper/GlobalSearchMapper.java` | 索引数据来源（MySQL 权威表） | MIG-03 |
| `backend/.../model/SearchDocument.java` | ES 索引文档 `{type,title,subtitle}` | MIG-03 |
| `backend/.../model/SearchHitVO.java` | 检索命中项契约 `{type,title,subtitle}` | MIG-03 |
| `backend/.../service/GlobalSearchServiceTest.java` | 检索服务测试（空关键词/索引未就绪/ES 异常/清洗） | MIG-03 |
| `backend/.../service/SearchIndexServiceTest.java` | 索引刷新测试（重建/失败标记） | MIG-03 |
| `backend/.../controller/GlobalSearchControllerTest.java` | 接口契约测试（200/400） | MIG-03 |

未修改：`package.json`、`package-lock.json`、`api/http.ts`、全局样式、既有路由表。

---

## 7. 前后对比

| MIG | 行为前 | 行为后 | 视觉/文件 | 证据 |
| --- | --- | --- | --- | --- |
| MIG-01 | 分析页 3 Tab，无预测入口 | 4 Tab；预测 Tab 展示预测值/趋势/MAPE/版本/生成时间；与分析页岗位族筛选共享 | `AnalysisView` 追加 tab；`PredictionPanel` 增加 props | 浏览器 4 Tab + 筛选同步 |
| MIG-02 | 无复核页面 | `/admin` 可查待复核列表，驳回原因必填，通过/驳回真实生效 | 新增面板与 api；`AdminView` 追加 tab | 浏览器驳回/通过均成功 |
| MIG-03 | 无全局栏 | 顶栏 ES 全文检索岗位/技能/企业 + 真实通知 | 新增组件、ES 索引与后端检索接口 | 浏览器 9/9 检索验证 |
| MIG-04 | 采集/补录无独立入口 | 新增 `/collect` 独立路由并挂载 `CollectPanel`，支持任务执行与手工补录 | 新增路由与面板 | 浏览器回归 |
| MIG-07 | — | 既有页面行为不变 | 无修改 | 7 路由回归通过 |

---

## 8. 验证与回归

| 验证类别 | 验证项 | 命令/步骤 | 预期 | 实际 | 证据标签 | 结论 |
| --- | --- | --- | --- | --- | --- | --- |
| 静态 | 前端单元测试 | `cd frontend; npm test` | 全绿 | 51 文件 / 315 用例通过 | `[观察]` | `PASS` |
| 静态 | 生产构建 | `cd frontend; npm run build` | 成功 | 230 模块，成功 | `[观察]` | `PASS` |
| 静态 | 后端 data-service 测试 | `mvn -pl data-service test` | 全绿 | 684 用例通过 | `[观察]` | `PASS` |
| 既有回归 | 7 条既有路由 | 真实登录后逐页 | 标题/路由正确 | 通过 | `[观察]` | `PASS` |
| 既有回归 | 角色守卫 | 系统管理员访问 `/data-quality` | 回退看板 | 回退 `/dashboard` | `[观察]` | `PASS` |
| 新功能 | 分析页 4 Tab | 浏览器 | 4 Tab 且含需求预测 | 通过 | `[观察]` | `PASS` |
| 新功能 | 预测共享筛选 | 岗位族设为 `SOFTWARE_RD` 后进入预测 | 预测面板同步该值 | 同步为 `SOFTWARE_RD` | `[观察]` | `PASS` |
| 新功能 | 预测结果/错误态 | 浏览器 | 有结果或显式提示 | 本机返回 503「依赖服务暂不可用」，界面显式提示 | `[观察]` | `PASS`（显式失败） |
| 新功能 | 复核列表 | 浏览器 | 渲染列表/空态 | 正常 | `[观察]` | `PASS` |
| 新功能 | 复核驳回 | 临时安全管理员 UI | 驳回成功且原因必填 | 复核单 4 驳回成功 | `[观察]` | `PASS` |
| 新功能 | 复核通过 | 临时安全管理员 UI | 通过并生效 | 复核单 5 通过；账号被停用、会话失效 | `[观察]` | `PASS` |
| 接口 | 停用后登录 | API | 拒绝登录 | 「账号已停用」 | `[观察]` | `PASS` |
| 接口 | 看板数据 | 浏览器 | 有数据或显式空态 | `jobDemandTotal=3` | `[观察]` | `PASS` |
| 接口 | 通知 | 浏览器 | 真实数据/空态 | 返回 1 条导入完成通知 | `[观察]` | `PASS` |
| 接口 | ES 索引刷新 | `GET /_cat/indices/talent_search` | 索引存在且有文档 | `talent_search` 692 文档 | `[观察]` | `PASS` |
| 接口 | 全局检索接口 | `GET /global/search?keyword=...` | 返回命中 | `Java` 5 条、`工程师` 15 条、`科技` 15 条 | `[观察]` | `PASS` |
| 新功能 | 顶栏检索（ES） | 浏览器搜索 `Java`/`科技` | 真实命中且可跳转 | 9/9 断言通过；岗位→`/analysis`、企业→`/dashboard` | `[观察]` | `PASS` |
| 视口 | 1280×720 | `/dashboard`、`/analysis`、`/admin` | 无横向溢出 | `overflow=0` | `[观察]` | `PASS` |
| 控制台 | 页面脚本错误 | 全流程 | 0 | 0 | `[观察]` | `PASS` |
| E2E 套件 | `npx playwright test`（`E2E_ENABLED=1`，admin 账号） | 全部 | 通过 | 1 通过 / 3 跳过 / 13 失败 | `[观察]` | `FAIL` |
| E2E 说明 | 失败原因 | 检查 `error-context.md` | — | 角色专用账号缺失（数据分析员/专业负责人）、既有测试选择器过期（如 `kpi-skill-heat` 已不存在）、夹具/种子数据与模型配置未就绪 | `[观察]` | `N/A`（环境/测试维护问题，未作为回归依据） |

补充说明：MIG-02 的写操作由临时安全管理员账号完成；验证后该账号已停用。MIG-01 的预测成功态未在本机出现，原因是外部大模型依赖不可用；界面按 INV-07 显式失败，成功态由 `PredictionPanel.test.ts` 覆盖。

---

## 9. Mock / 缺口 / 限制

### 9.1 缺口

| 缺口 | 类型 | 说明 | 对应计划 | 证据标签 |
| --- | --- | --- | --- | --- |
| 预测成功态 | 环境限制 | 本机未配置可用外部大模型，接口返回 503；界面显式失败 | REQ-72/AC-98 | `[观察]` |
| ES 索引实时性 | 设计约束 | 索引为启动 + 每 5 分钟全量刷新，导入完成后最长 5 分钟可见；非实时同步 | AD-13 / v3.78.0 | `[观察]` |
| E2E 套件 | 测试维护缺口 | 选择器过期、缺少角色账号与种子数据，不能作为回归证据 | T108/T149/T204/T241 | `[观察]` |

### 9.2 已关闭裁决

| 事项 | 结论 |
| --- | --- |
| 复核页落点 | `/review` 独立路由 |
| 参数配置落点 | `/params` 独立路由 |
| 采集补录 | `/collect` 独立路由 |
| 预测 Tab | 修订 spec 为 4 Tab 并实施 |
| 全局检索 | 采用 ES 只读索引 `talent_search`，MySQL 权威源 |

### 9.3 不迁移的原型 Mock

| 项目 | 原型实现 | 处理 |
| --- | --- | --- |
| 演示账号/角色切换 | 固定账号、前端切换 | 不迁移（JWT + 服务端角色） |
| localStorage 演示状态 | 前端持久化 | 不迁移 |
| 全局搜索 | 页面正文扫描 | 替换为 ES 只读索引检索 |
| PDF 导出 | DOM 截图 + jsPDF | 不迁移（后端导出） |
| 大文件解析 | 浏览器 SheetJS | 不迁移（分片上传） |

---

## 10. MIG 最终状态

| MIG | 实施结果 | 既有回归 | 接口连通 | 端到端 | 最终状态 | 说明 |
| --- | --- | --- | --- | --- | --- | --- |
| MIG-01 预测 Tab | 已实施 | `PASS` | `PASS`（读取；本机 503 显式失败） | `PASS`（4 Tab/共享筛选/错误态） | `Completed` | 成功态受本机模型配置限制，组件测试覆盖 |
| MIG-02 复核中心 | 已实施 | `PASS` | `PASS`（列表/驳回/通过） | `PASS` | `Completed` | 临时账号已验证并停用 |
| MIG-03 全局栏 | 已实施 | `PASS` | `PASS`（通知/检索） | `PASS` | `Completed` | ES 索引 692 文档；检索 9/9 通过 |
| MIG-04 采集补录 | 已实现 | — | — | — | `Completed` | `/collect` 独立路由 |
| MIG-05 参数配置 | 已实现 | — | — | — | `Completed` | `/params` 独立路由 |
| MIG-06 数据质量 | 不迁移 | — | — | — | 不适用 | 既有已覆盖 |
| MIG-07 既有页面 | 未修改 | `PASS` | `PASS`（读取路径） | `PASS` | `Completed` | 写路径未逐项验证 |

---

## 11. 文档同步与清理

### 11.1 文档同步

| 文档 | 是否需要更新 | 本阶段处理 | 后续动作 |
| --- | --- | --- | --- |
| `spec.md` | 是 | 已修订 AC-41 与版本号（v2.49.0） | 人工复核措辞 |
| `plan.md` | 是 | 已新增全局检索 ES 方案，版本升至 v3.78.0 | 人工复核 |
| `tasks.md` | 否 | 未修改 | 人工勾选 T287/T309/T057 等任务 |
| 后端依赖 | 是 | `data-service` 新增 `spring-boot-starter-data-elasticsearch`（用户授权） | 无 |
| api 封装/接口定义 | 是 | 已新增 `approvals.ts`、`global.ts` | 无 |
| 路由/组件/样式 | 是 | 已追加，未覆盖既有项 | 无 |
| 上游原型产物 | 否 | 未修改 | — |

### 11.2 运行生命周期与清理

| 项目 | 实际值 |
| --- | --- |
| 服务状态 | 前端 5173、网关 8080、user 8081、ai 8082、data 8083、curriculum 8084 均运行中（按用户要求保留，便于查看） |
| 依赖基础设施 | MySQL 3306、Redis 6379、RocketMQ 9876、Nacos 8848、Elasticsearch 9200 均在运行 |
| ES 索引 | `talent_search` 已创建，692 文档；启动与每 5 分钟全量刷新 |
| 浏览器存储 | 验证使用独立上下文，结束清空 |
| 临时数据 | 临时账号 `mig_sec_674662` 已停用（不删除） |
| 生成物 | 本轮临时脚本、临时截图已删除；`test-results/` 已清理 |
| 构建产物 | `frontend/dist` 为既有目录，本轮构建覆盖（未纳入版本控制） |
| 工作树 | 仅 §6 所列文件与本报告变化；他人改动未被覆盖 |

---

## 12. 下一阶段

| 事项 | 状态 | 入口 |
| --- | --- | --- |
| 预测成功态 | 待环境 | 配置可用外部大模型后回归 AC-98 成功路径 |
| ES 索引实时性 | 可选优化 | 当前 5 分钟全量刷新；如需近实时可改为导入完成事件增量更新 |
| E2E 套件 | 待维护 | 更新过期选择器、准备角色账号与种子数据后再执行 |
| 任务勾选 | 待人工 | T287（复核）、T309（预测）、T057/T058（全局栏）、T274/T275（ES 检索） |
| 其他 | 完成 | MIG-01/02/03/07 已通过本轮验证 |

---

## 13. 补充：数据导入与分析对齐原型（2026-12-04）

### 13.1 裁决与落地

| 项目 | 裁决 | 落地 |
| --- | --- | --- |
| 文件格式与体积 | XLSX/CSV/JSON；单文件 3GB；≤50MB 浏览器本地解析；>50MB 提示转后台；>500MB 提示按 500MB 分批 | `importFilePreview.ts` 本地解析 XLSX/CSV/JSON；`ChunkUploader` 展示行列数、必填缺失、超限/分批/解析失败提示 |
| 必填字段 | 6 项全部强制：公司名称、岗位名称、工作城市、行业分类、技能要求、发布日期 | `ImportValidateService`、`ImportSpecService`、标准字段字典（33 项） |
| 数据校验触发 | 保存映射仅保存；显式点击「开始数据校验」才校验入库 | `PUT /mapping` 保持 PENDING；新增 `POST /imports/tasks/{id}/validate`；前端双按钮 |
| 重复判定 | 岗位名称 + 公司名称 + 工作城市 | `ImportRecordPolicy`、`DuplicateCheckService`、`DataQualityService`、`JobRecordMapper` 同口径 |
| 步骤 4 分析 | 自动触发 | `StepAnalysisPanel` 保留自动 POST `/analysis` |
| 步骤文案 | 上传文件/字段映射/数据校验/自动分析/完成 | `ImportOverview` 五步标签同步 |

### 13.2 验证结果

| 验证项 | 结果 | 证据 |
| --- | --- | --- |
| 后端单测 | `PASS` | `mvn -pl data-service test`：690 tests，0 failures |
| 前端单测 | `PASS` | `npm test`：325 tests，52 files 全通过 |
| 前端构建 | `PASS` | `npm run build` 成功（新增 xlsx 依赖） |
| 接口端到端 | `PASS` | 3 行 CSV：valid=2、duplicate=1（同公司同岗位同城市、日期不同）、missing=1（缺技能要求）；保存映射后状态仍 PENDING，validate 后入库；规范返回 6 必填字段与 3 种格式 |
| 浏览器 | `PASS` | 登录后 `/import` 五步标签正确；上传提示「支持 XLSX、CSV、JSON 格式，单个文件不超过 3GB」 |

### 13.3 运行与清理

| 项目 | 实际值 |
| --- | --- |
| data-service | 已使用 `ROCKETMQ_NAME_SERVER=localhost:9876` 等开发环境变量重启，端口 8083 |
| 前端 | 5173 运行中（Vite 热更新已加载本轮改动） |
| 测试数据 | 端到端验证任务 `IMP-20261204-002` 保留在库内，便于查看导入结果 |
| 临时产物 | `%TEMP%\import-e2e.ps1`、`import-e2e.mjs`、`import-e2e.csv` 与验证截图已删除 |

---

## 14. 补充：数据口径修正与布局回归（2026-12-04）

### 14.1 用户裁决

| 问题 | 裁决 | 落地 |
| --- | --- | --- |
| 技能要求未落库 | 写入并补历史数据 | 新增 `skill_requirement` 入库；`backfill-job-skill-requirement.sql` 回填历史（453 行中回填 26 行） |
| 必填完整率仍按 4 项 | 6 项且按入库记录 | `countRequiredFieldComplete` 改为 `job_record` 6 项非空 |
| 有效记录数同名不同义 | 统一排除重复 | `ValidationStats` 增加 `passedRecords`；`validRecords` 与结果页一致 |
| 企业本季新增口径不一致 | 统一按发布时间 | `countNewCompanies` 改用 `publish_date` |
| 异常薪资口径 | 含缺失薪资 | `countAbnormalSalary` 将 NULL/空薪资计入异常 |
| 分母为 0 | 显式占位 | 完整率/归一化/质量评分返回 null，前端显示“无法计算” |
| 紧缺标签无数据 | 显式占位 | 无已打标标签时 `shortageCount=null`，看板显示“无法计算” |
| 质量评分分母 | 改为去重 | `countFormalRecords` 增加 `duplicate_flag = 0` |

### 14.2 布局修复

| 页面 | 修复 |
| --- | --- |
| 分析页 | ≤1200 时 4 张 KPI 卡改 2×2；4 个表格加横向滚动容器；组合图全为 0 时显示“暂无数据” |
| 建议页 | 顶部 4 个统计改为卡片样式；≤1200 主区域改单列；评审阶段表加横向滚动 |
| 看板 | 技能热度无数据时显示“暂无数据”；“本季新增”改为“本期新增” |
| 导入结果 | 完整率/归一化完整度分母为 0 时显示“无法计算” |

### 14.3 验证结果

| 验证项 | 结果 | 证据 |
| --- | --- | --- |
| 后端单测 | `PASS` | 691 tests，0 failures |
| 前端单测 | `PASS` | 325 tests，52 files |
| 前端构建 | `PASS` | `npm run build` 成功 |
| 接口端到端 | `PASS` | 3 行数据：passed=2、valid=1、duplicate=1、missing=1；完整率 66.7%；异常薪资 1；企业去重主体=本期新增=2；紧缺=无法计算 |
| 技能要求落库 | `PASS` | 任务 67 两条岗位记录 `skill_requirement='Java;Spring'` |
| 布局回归 | `PASS` | 1280×720 与 1024×768 截图确认 KPI 2×2、建议页单列、建议统计卡、图表空态 |
| 运行状态 | `PASS` | data-service 已重启并健康（8083）；前端 5173 热更新 |

### 14.4 清理

| 项目 | 实际值 |
| --- | --- |
| 临时脚本 | `.tmp-layout-audit.mjs`、`.tmp-verify.mjs` 已删除 |
| 验证截图 | `%TEMP%\layout-audit` 已删除 |
| 测试数据 | 任务 66/67 保留在库内用于查看导入结果与口径 |

---

## 15. 补充：打标状态与技能新增口径（2026-12-04）

### 15.1 用户裁决

| 问题 | 裁决 | 落地 |
| --- | --- | --- |
| AI 打标失败 | 先修打标链路 | 已定位根因：`ai_db.model_config` 为空，无可用模型；需配置模型后重跑 |
| 打标未完成 KPI | 显式“标注进行中” | 看板技能热度/AI 协同、分析页岗位类别/课程覆盖返回 `labelingInProgress` 并展示 |
| 新增技能数 | 改为首次出现 | `countNewSkillTags` 改为历史未出现的技能标签数 |
| 热度同比上期 0 | 显示“新晋” | `SkillHeatCalculator.Heat.newTag` + `SkillTrendVO.SkillDetail.isNew`，前端同比列显示“新晋” |

### 15.2 验证

| 验证项 | 结果 | 证据 |
| --- | --- | --- |
| 后端单测 | `PASS` | 691 tests |
| 前端单测 | `PASS` | 325 tests |
| 前端构建 | `PASS` | `npm run build` |
| 标注中透出 | `PASS` | skill-heat `labelingInProgress=true`、ai-collab `true`、analysis jobCategory/courseCoverage `true` |
| 浏览器 | `PASS` | 看板 AI 协同岗位结构、分析页重点岗位类别均显示“标注进行中” |
| 模型连通性 | `PASS` | 模型 13（deepseek-flash，API）连接成功，延迟 1351ms |
| 打标重跑 | `PASS` | 任务 65/67/64 全部重跑并 COMPLETED；任务 64 34/34 条完成打标，7 个岗位族 |
| 标注完成后复核 | `PASS` | Q4 看板去重标签 1、紧缺 170、AI 协同 0.0%；分析页岗位类别 1、课程覆盖 100%、热度均值 70；数据质量评分 21.4%；最近导入全部 COMPLETED |
| 新晋展示 | `PASS` | 技能热度趋势 Java 行同比列显示“新晋” |

### 15.3 收尾

| 项目 | 状态 |
| --- | --- |
| 配置 AI 模型 | 已完成（模型 13，ENABLED） |
| 重跑失败任务 | 已完成（64/65/67） |
| 标注完成后复核 | 已完成，页面已从“标注进行中”切换为真实数值 |

---

## 16. 补充：验证数据清理与展示细化（2026-12-04）

### 16.1 处理结果

| 项目 | 裁决/处理 | 结果 |
| --- | --- | --- |
| 验证数据清理 | 清理 65/67 | 同时清理任务 66（同一批 e2e 验证导入，且引用任务 65 的记录）；删除 4 条岗位、10 条标签、6 条临时记录与相关企业 |
| 失败原因残留 | 重跑成功即清空 | `markTaggingCompleted` 同时置 `error_message = NULL` |
| 紧缺样本 | 低于阈值显示样本不足 | 去重标签 <10 时显示“样本不足（原值）”，保留原值 |
| 编辑/补录必填 | 以原型图为准 | 原型手工补录为岗位/企业/城市/来源渠道/来源链接，不是 6 项，维持现状不改 |

### 16.2 验证

| 验证项 | 结果 | 证据 |
| --- | --- | --- |
| 后端单测 | `PASS` | 691 tests |
| 前端单测/构建 | `PASS` | 325 tests；`npm run build` |
| 清理后数据 | `PASS` | 正式记录 307、软件相关 64、质量评分 20.8%；最近导入为 64/63/62/61/60，无 65/66/67 |
| Q4 看板 | `PASS` | 去重标签 0、紧缺无法计算、无“标注进行中” |
| 样本不足提示 | `PASS` | 2024 年度视图显示“紧缺 样本不足（170）” |

---

## 17. 补充：原型图 KPI 口径核对（2026-12-04）

### 17.1 核对结论

| 指标 | 原型图实现 | 项目现状 | 裁决 |
| --- | --- | --- | --- |
| 重点岗位类别 | `agg.catCount` = 模拟数据中 `CATEGORY_COUNT=86` 个随机类别编号去重，无真实字段对应 | `countJobNames` 按 `EFFECTIVE_JOB` 统计 `COUNT(DISTINCT job_name)` | 按岗位名称去重（已打标），保持不变 |
| 平均招聘周期 | `agg.cycleWeighted / jobs`，周期取岗位族常量（技术研发 24 / 数据与 AI 28 / 测试运维 20 / 产品设计 22 天），为模拟值 | `averageRecruitDays` = 发布日期至 `COALESCE(collected_at, created_at)` 平均天数 | 保持发布日期→导入时间近似，保持不变 |

### 17.2 文档同步

| 文档 | 变更 |
| --- | --- |
| `spec.md` | v2.53.0：REQ-39 明确“重点岗位类别=已打标有效岗位的岗位名称去重数”，平均招聘周期复核确认保持近似口径 |
| `plan.md` | v3.82.0：记录两项 KPI 的现有实现与口径来源 |
| 代码 | 无需改动，现有实现与裁决一致 |

### 17.3 验证

| 验证项 | 结果 | 证据 |
| --- | --- | --- |
| 数据分布核对 | `PASS` | 去重有效记录 307；已打标岗位名称去重 59、全部岗位名称去重 292；岗位族 3 类（SOFTWARE_RD 40 / TEST_OPS 13 / DATA_AI 11） |
| 现有实现一致性 | `PASS` | `AnalysisKpiService` 使用 `EFFECTIVE_JOB` + `countJobNames`；`computeRecruitCycle` 使用 `Scope.TOTAL` + `averageRecruitDays` |

---

## 18. 补充：前端逐页视觉重构（2026-12-04）

### 18.1 用户裁决

| 问题 | 裁决 | 落地 |
| --- | --- | --- |
| 样式实现路线 | 引入 Tailwind 3 | `tailwindcss@3.4.3` + `postcss` + `autoprefixer`；关闭 preflight |
| 重构顺序 | 壳层 → 看板起逐页 | 已完成全局壳层与看板；剩余页面按 分析 → 建议 → 课程 → 导入 → 质量 → 报告 → 系统管理 → 登录 |

### 18.2 实现范围

| 文件/资源 | 变更 |
| --- | --- |
| `frontend/tailwind.config.js`、`postcss.config.js` | 新增；content 覆盖 `index.html` 与 `src/**/*.{vue,ts}`，`corePlugins.preflight=false` |
| `frontend/src/styles/index.css` | 注入 `@tailwind base/components/utilities`；补充 `.num`、`svg.ic`、`.side-scroll`、`.content-scroll` |
| `frontend/src/assets/prototype-sprite.svg`、`App.vue` | 从原型提取 89.7KB 图标雪碧并由 App 内联，页面用 `<use href="#i-*">` |
| `MainLayout.vue` | 232px 深蓝侧栏 + 64px 顶栏；品牌/学校/分组图标导航/数据状态；移除折叠按钮 |
| `GlobalBar.vue` | 原型搜索框（含 ⌘K）与通知按钮样式；保留检索/通知逻辑与 testid |
| `DashboardView.vue` | max-w-1560 + 12 栅格；页头/筛选条/KPI/趋势/排行/区域/紧缺/AI/明细/质量按原型排布 |
| `StatCards.vue` | 4 张 KPI 卡改为原型卡片样式（28px 数值、图标、同比徽标、微图） |
| `JobTrendChart.vue` | 原型卡片头、三族图例、折线配色、浮层与底部分族汇总 |
| `AiCollabStructure.vue` | 原型环形图卡片（132px、图例、同比 PP） |
| `BottomCards.vue` | 根节点 `display:contents` + `order-*` 参与外层栅格；新增 `middle` 插槽；技能排行/区域/明细/质量改为原型卡片 |
| `MainLayout.test.ts` | 折叠用例改为固定 232px 断言 |

### 18.3 验证

| 验证项 | 结果 | 证据 |
| --- | --- | --- |
| 前端单测 | `PASS` | 52 文件 / 325 用例通过 |
| 前端构建 | `PASS` | `npm run build` 成功；CSS 95.44 kB（gzip 15.72 kB） |
| 1440×900 布局 | `PASS` | 侧栏 232×900；顶栏 64 高；KPI 4 卡同排（y=285）；趋势 768 + 排行 376；区域 474 + 紧缺 376 + AI 278；明细 768 + 质量 376 |
| 1024×768 布局 | `PASS` | 侧栏 232；KPI 2×2；趋势/排行整行；区域 301 + 紧缺 237 + AI 174；无横向溢出（scrollWidth=1024） |
| 控制台 | `PASS` | 无脚本错误；登录页 `/api/v1/brand/stats` 401 为既有公开接口行为，404 为静态资源，均不影响看板 |
| 截图 | `PASS` | `C:\Users\yjx\AppData\Local\Temp\pw-verify\dashboard-1440.png`、`dashboard-1024.png` |

### 18.4 文档同步

| 文档 | 变更 |
| --- | --- |
| `plan.md` | v3.83.0：记录 Tailwind 接入、壳层与看板栅格方案、剩余页面顺序 |
| `spec.md` | 不改：视觉重构不改变业务行为与验收口径 |
| 本报告 | 追加本节 |

---

## 19. 补充：岗位与技能分析页重构与四类岗位族（2026-12-04）

### 19.1 用户裁决

| 问题 | 裁决 | 落地 |
| --- | --- | --- |
| 岗位族是否新增“产品设计” | 新增第 4 类 | `PRODUCT_DESIGN` 进入打标提示词、规则预判、趋势与筛选 |
| 岗位明细是否支持技能下钻 | 增加 | 核心技能标签可点击，按 `skillTagId` 重新聚合 |
| 城市卡是否增加最高薪酬城市 | 增加 | 后端新增按城市平均月薪聚合 |
| AI 相关文案 | 改为“AI 协同岗位占比” | 分析页 KPI 副文案同步 |
| 默认周期回退 | 按有效岗位回退 | 最新发布日期仅统计去重且已打标且岗位族非空的有效岗位 |
| 历史“产品设计”数据 | 不重跑，仅新数据 | 现有 307 条不重新调用模型；`PRODUCT_DESIGN` 当前为 0 |

### 19.2 实现

| 文件/模块 | 变更 |
| --- | --- |
| `JobFamilyService` | 新增 `PRODUCT_DESIGN`，枚举映射与校正校验扩为 4 类 |
| `RuleBasedTaggingClassifier` | 新增产品设计关键词，判定顺序 测试运维 > 数据与 AI > 产品设计 > 软件研发 > 非计算机 |
| `ModelHttpClient` | 岗位族提示词扩为 4 类 |
| `JobTrendService` | `JOB_FAMILIES` 增加 `PRODUCT_DESIGN` |
| `JobNameSkillCount` / `JobDetailMapper.xml` | 核心技能查询返回 `tagId` |
| `JobStructureVO` | 明细新增 `coreSkillTags`；城市分布新增 `highestSalaryCity`/`highestSalary` |
| `RegionCompareMapper(.xml)` | 新增按城市平均月薪聚合 |
| `StatsMapper.xml` | `latestPublishDate` 改为仅有效岗位（去重 + 已打标 + 岗位族非空） |
| `AnalysisView.vue` | 按原型 12 栅格重构；核心技能点击下钻；城市卡最高增速/最高薪酬；KPI 文案与 4 类岗位族 |
| `PredictionPanel.vue` | 按原型预测卡重构；岗位族增加产品设计；保留真实接口与显式失败 |
| 前端筛选 | 看板/分析/数据质量/预测岗位族统一增加“产品设计” |

### 19.3 验证

| 验证项 | 结果 | 证据 |
| --- | --- | --- |
| 前端单测 | `PASS` | 52 文件 / 326 用例通过 |
| 前端构建 | `PASS` | `npm run build` 成功 |
| data-service 全量测试 | `PASS` | `mvn -q -pl data-service test` 退出码 0 |
| ai-service 全量测试 | `PASS` | `mvn -q -pl ai-service test` 退出码 0 |
| 1440×900 布局 | `PASS` | KPI 4 卡同排（y=285）；组合图 768 + 城市卡 376；岗位表整行；无横向溢出 |
| 1024×768 布局 | `PASS` | KPI 2×2；筛选条单行；组合图/城市卡整行；表格横向滚动；无横向溢出 |
| 技能下钻 | `PASS` | 点击核心技能 `C++`：明细 6 行 → 1 行，出现“技能：C++”标记；重置后恢复 6 行 |
| 默认周期回退 | `PASS` | 最新发布日期回退口径改为有效岗位后，默认落到 2025Q3（16 条有效岗位），不再落空季度 |
| 城市最高薪酬 | `PASS` | 2025Q3 数据无 `salary_std`，页面显式“无数据”；接口与单测覆盖有薪资场景 |
| 产品设计历史数据 | `N/A` | 按裁决不重跑；当前 `PRODUCT_DESIGN=0`，后续新导入生效 |

### 19.4 文档同步

| 文档 | 变更 |
| --- | --- |
| `spec.md` | v2.54.0：岗位族 4 类、技能下钻、最高薪酬城市、AI 协同文案、默认周期按有效岗位回退 |
| `plan.md` | v3.84.0：记录后端字段、SQL 与前端重构方案 |
| 本报告 | 追加本节 |

---

## 20. 补充：专业调整建议页重构（2026-12-04）

### 20.1 用户裁决

| 问题 | 裁决 | 落地 |
| --- | --- | --- |
| KPI 是否增加细分 | 增加 | 新增高优先级、方向新增/优化、课程新增/重构等统计字段 |
| 查看依据方式 | 卡片内展开 | 点击后在建议卡片内展开，右栏同步当前选中依据 |
| 状态筛选 | 保留 | 保留全部/待确认/已确认/归档参考 |

### 20.2 实现

| 文件/模块 | 变更 |
| --- | --- |
| `SuggestionListVO.SuggestionStats` | 新增 `highPriorityCount`/`directionNewCount`/`directionOptimizeCount`/`courseNewCount`/`courseRefactorCount` |
| `SuggestionListService` | 读取全量建议行在内存统计；描述含“新增”或“补充”计为新增，其余计优化/重构 |
| `SuggestionsView.vue` | 按原型 12 栅格重构：窗口横幅、4 张细分 KPI 卡、8 列建议卡列表 + 4 列右栏、评审时间线、影响评估双进度条 |
| 建议列表 | 默认展示前 4 条，支持“加载全部 N 条”；保留类型页签与状态筛选 |
| 依据展示 | 卡片内展开 + 右栏同步；依据按 id 缓存，避免重复请求 |
| 标题/页脚 | 按目标课程体系动态显示“{年份} 级”，不再硬编码 2027 |
| 评审进度 | 兼容“已完成/已通过/进行中/评审中”等状态文案，显示完成比例与时间线 |

### 20.3 验证

| 验证项 | 结果 | 证据 |
| --- | --- | --- |
| 前端单测 | `PASS` | 52 文件 / 326 用例通过；建议页 9 用例通过 |
| 前端构建 | `PASS` | `npm run build` 成功 |
| data-service 全量测试 | `PASS` | `mvn -q -pl data-service test` 退出码 0 |
| 1440×900 布局 | `PASS` | KPI 4 卡同排（y=293）；列表 768 + 右栏 376；右栏依据/评审/影响纵向排列；无横向溢出 |
| 1024×768 布局 | `PASS` | KPI 2×2；列表与右栏单列；无横向溢出 |
| 列表加载 | `PASS` | 建议总数 27，默认展示 4 条；“加载全部 27 条”可展开 |
| 依据展开 | `PASS` | 点击首条“查看依据”，卡片内展开依据且右栏同步；再次点击收起 |
| 统计细分 | `PASS` | 总数 27（高优先级 21）、专业方向 3（新增 0 · 优化 3）、课程调整 6（新增 1 · 重构 5）、知识技能点 18 |
| 截图 | `PASS` | `C:\Users\yjx\AppData\Local\Temp\pw-verify\suggestions-1440.png`、`suggestions-1024.png` |

### 20.4 文档同步

| 文档 | 变更 |
| --- | --- |
| `spec.md` | v2.55.0：REQ-47/AC-47 增加统计细分、卡片内依据与状态筛选 |
| `plan.md` | v3.85.0：记录统计字段、内存统计口径与前端重构方案 |
| 本报告 | 追加本节 |

---

## 21. 补充：课程与技能点页重构（2026-12-04）

### 21.1 用户裁决

| 问题 | 裁决 | 落地 |
| --- | --- | --- |
| KPI 细分 | 以原型为主，后端改、前端细分 | 新增 `added_version` 与本版新增统计；前端展示核心/方向/实践、本版新增、高优先级、覆盖率 |
| 自定义课程目录 | 保持 3 个固定目录 | 仍为 CORE/DIRECTION/PRACTICE |
| 更新动作 | 新增课程更新任务 | 新增 `course_update_task` 表与创建/列表接口，前端弹窗与任务列表 |

### 21.2 实现

| 文件/模块 | 变更 |
| --- | --- |
| `deploy/mysql/alter-skill-point-added-version.sql` | `skill_point.added_version` 新增并按所属体系当前版本回填 |
| `SkillPointMapper` | 新建技能点时通过课程→体系子查询写入 `added_version` |
| `CourseOverviewMapper/Service` | 新增 `countNewSkillPointsInVersion`，概览返回本版新增数 |
| `deploy/mysql/create-course-update-task.sql`、`schema-dev.sql` | 新增 `course_update_task` 表 |
| `CourseUpdateTaskVO/Command/Mapper/Service/Controller` | 新增课程更新任务创建/列表接口，类型 3 类、说明必填 |
| `CoursesView.vue` | 按原型重构：体系横幅、3 张细分 KPI、3 列目录 + 9 列详情、单元课时结构、更新任务、更新提示卡片 |
| 前端 API | 新增 `fetchCourseUpdateTasks`、`createCourseUpdateTask` |

### 21.3 验证

| 验证项 | 结果 | 证据 |
| --- | --- | --- |
| 前端单测 | `PASS` | 课程页 12 用例通过；全量 326 用例此前通过 |
| 前端构建 | `PASS` | `npm run build` 成功 |
| curriculum-service 全量测试 | `PASS` | `mvn -q -pl curriculum-service test` 退出码 0 |
| 1440×900 布局 | `PASS` | 3 张 KPI 同排（y=293）；课程目录 262 + 详情 866（3/9）；无横向溢出 |
| 1024×768 布局 | `PASS` | KPI 2+1 换行；目录与详情单列；无横向溢出 |
| 概览细分 | `PASS` | 课程总数 12（核心 6/方向 4/实践 2）、技能点 84（本版新增 84）、高优先级 0、覆盖率 0.0% |
| 课程单元结构 | `PASS` | 详情展示单元课时占比条与列表（所选课程 1 个单元） |
| 更新任务 | `PASS` | 浏览器创建“E2E 验收更新任务（可删除）”，任务列表即时展示；验证后已从库中删除 |
| 截图 | `PASS` | `C:\Users\yjx\AppData\Local\Temp\pw-verify\courses-1440.png`、`courses-1024.png` |

### 21.4 文档同步

| 文档 | 变更 |
| --- | --- |
| `spec.md` | v2.56.0：REQ-17/52、AC-22/52 增加细分统计与课程更新任务 |
| `plan.md` | v3.86.0：记录 `added_version`、概览统计、更新任务表与接口、前端重构方案 |
| 本报告 | 追加本节 |

---

## 22. 补充：原型与前端一致性核查（2026-12-04）

### 22.1 已完成视觉重构

| 页面/区域 | 状态 | 说明 |
| --- | --- | --- |
| 全局壳层（侧栏/顶栏/搜索/通知） | 已完成 | 232px 侧栏 + 64px 顶栏 |
| 产业数据看板 `/dashboard` | 已完成 | 4 KPI、8+4 / 5+4+3 / 8+4 栅格 |
| 岗位与技能分析 `/analysis` | 已完成 | 4 KPI、四 Tab、技能下钻、预测卡 |
| 专业调整建议 `/suggestions` | 已完成 | KPI 细分、卡片内依据、评审时间线 |
| 课程与技能点 `/courses` | 已完成 | 3 KPI 细分、3 列目录 + 9 列详情、更新任务 |
| 数据导入 `/import` 外框 | 已完成 | 页头、3 KPI、8/4 栅格、五步流程、规范/任务/识别栏 |
| 数据质量管理 `/data-quality` | 已完成 | 4 KPI、问题清单、清洗规则、治理台账、定位维护卡 |
| 导入页内层面板 | 已完成 | 上传、映射、校验、分析、完成、任务列表、质量规则按钮与卡片统一 |
| 登录页 `/login` | 已完成 | 46% 深蓝品牌区 + 54% 浅色表单区，按钮/输入框对齐原型 |

### 22.2 待继续处理

| 页面/区域 | 差距 | 处理建议 |
| --- | --- | --- |
| 报告与成果 `/reports` | 功能区块齐全，但表单/卡片视觉未统一到原型 | 按原型 12 栅格重排并统一卡片样式 |
| 系统管理 `/admin` | 功能 Tab 齐全，视觉仍为旧式面板 | 按原型概览卡 + 分区 Tab 样式重构 |
| `tasks.md` | 未随本轮新增的课程更新任务、岗位族四类等同步 | 后续统一勾选/补任务 |

### 22.3 原型与权威文档的有意差异（不作为缺陷）

| 项目 | 原型 | 当前实现/文档 | 原因 |
| --- | --- | --- | --- |
| 导入文件上限 | 200MB | 3GB，≤50MB 浏览器解析 | spec v2.50 用户裁决 |
| 导入必填字段 | 5 项（无公司名称） | 6 项（含公司名称） | 用户裁决 |
| 数据采集与补录 | 独立菜单 | `/collect` 独立路由 | 用户裁决 |
| 参数配置/关键操作复核 | 独立路由 | `/params`、`/review` 独立路由 | 用户裁决 |
| 演示/模拟按钮 | 有 | 不迁移 | 避免假数据 |
| 系统管理演示角色切换 | 有 | 使用真实 JWT 角色 | 安全约束 |

### 22.4 本轮修复

| 问题 | 修复 |
| --- | --- |
| 课程详情“预览大纲”误触发 PDF 导出 | 改为滚动定位到大纲预览区，导出仍由独立按钮触发 |
| 导入页右侧顺序与原型不一致 | 调整为“导入规范 → 最近导入任务 → 字段识别说明” |
| 导入页视觉为旧式面板 | 页头、3 KPI、8/4 栅格、五步流程、右侧卡片统一为原型样式 |
| 迁移报告快照版本过期 | 更新为 spec v2.56.0 / plan v3.86.0，并标记视觉重构进行中 |

## 23. 补充：数据质量、导入内层面板与登录页（2026-12-04）

### 23.1 后端与数据边界修复

| 问题 | 根因 | 修复 | 验证 |
| --- | --- | --- | --- |
| 登录页品牌统计 401，定位文案显示“—/加载失败” | 网关 `AuthFilter` 仅放行登录接口，`/api/v1/brand/**` 被 JWT 拦截 | `AuthFilter` 增加品牌统计公开只读白名单；新增 `AC-33 brandStats_publicWithoutToken` 测试 | `AuthFilterTest` 全绿；浏览器 `brand=200`，登录页无错误 |
| 清洗规则列表为空，KPI 显示 0 条 | `clean_rule` 表无种子数据，内置四类规则未初始化 | 新增 `deploy/mysql/seed-clean-rules.sql`（幂等）并执行 | 质量页显示 4 条规则、启用 4 · 停用 0 |
| 问题清单“共 100 条”与待处理 144 不一致 | 接口单次 `LIMIT 100`，页面误用列表长度作为总数 | 表头改用 `overview.pendingCount`，超量时标注“展示前 100 条” | 1440/1024 截图与 DOM 断言通过 |

### 23.2 视觉与按钮统一

| 页面/组件 | 处理 |
| --- | --- |
| `DataQualityView.vue` | 4 KPI + 8/4 栅格 + 问题清单/规则/台账 + 定位维护卡；保留原有全部 testid |
| `ChunkUploader.vue` | 虚线拖拽区、圆形云图标、`#0f5b96` 主按钮；特性卡与“下一步：字段映射”对齐原型 |
| `MappingPanel.vue` / `StepValidatePanel.vue` / `StepAnalysisPanel.vue` / `StepCompletePanel.vue` | 主/次/危险按钮统一为 `h-8`、`#0d5596`、`#cfdbe8` 描边；移除旧蓝色与默认按钮样式 |
| `TaskList.vue` / `QualityRules.vue` / `ImportResultPanel.vue` | 搜索/刷新/行内操作/分页按钮统一为原型小号与文字链接样式 |
| `LoginView.vue` | 按原型重排为 46% 深蓝品牌区 + 54% 浅色表单区；登录按钮 `h-11`、`#0d5596`；保留全部 testid 与 AC-33 文案联动 |

### 23.3 验证

- 前端全量单测：328 通过；`npm run build` 通过。
- 浏览器：数据质量页 1440/1024 无横向溢出，4 KPI/100 条清单/4 条规则/5 条台账正常；导入页与登录页按钮高度一致（32/44px），无控制台错误。
- 后端：`AuthFilterTest`、`QualityIssueServiceTest` 通过。
- 文档：plan v3.87.0 补充 `/quality/overview`、`/quality/issues` 与品牌统计公开白名单。

### 23.4 仍待处理

- 报告与成果 `/reports`、系统管理 `/admin` 的整页视觉重构（含按钮统一）。
- `tasks.md` 同步课程更新任务、岗位族四类、质量接口与本次边界修复。

## 24. 补充：数据看板顶部 1:1 还原（2026-12-04 用户截图核对）

### 24.1 视觉还原

| 区域 | 处理 |
| --- | --- |
| 页头 | `重点看板` 徽标 + `分析周期：2025 年第三季度` + 绿色 `AI 自动分析完成` 胶囊 |
| 标题/副标题 | `长三角软件产业人才需求总览` + 覆盖城市/企业/有效招聘记录，去掉原“数据口径”后缀 |
| 右上操作 | `近 12 月/近 3 年` 趋势下拉、`导出看板`（Excel）、`生成简报`（整页打印为 PDF） |
| 筛选条 | 区域/行业/岗位族三项固定下拉 + `应用筛选` + `数据口径：去重职位数` + 右侧当前视图 |
| 周期控件 | 移除筛选条内季度/年度选择；分析周期默认取最新有效周期 |

### 24.2 数据口径（已确认）

- 区域：原型固定选项映射为省份→城市集合（江苏省/浙江省/安徽省/上海市；长三角全域=不过滤）。
- 行业：后端别名映射到库中实际行业分类；`软件和信息技术` 覆盖软件/计算机/互联网/移动互联网/游戏等，`数字金融` 覆盖金融/互联网金融等，`工业互联网` 覆盖制造业/汽车生产等，`人工智能` 覆盖 AI 相关。
- 未覆盖行业值暂不进入四个固定列（仅在全部行业/默认视图可见），后续由 AI 归类回填（未在本轮实现，需模型配置与回填方案）。
- 岗位族后端校验补齐 `PRODUCT_DESIGN`，与前端四类下拉一致。

### 24.3 验证

- 前端全量单测 328 通过；`npm run build` 通过。
- 后端 data-service 全量 693 通过。
- 接口实测（2025Q3）：默认 16；浙江省 7；软件和信息技术 16；江苏省/数字金融为 0（该季度无对应记录，属真实空结果）。
- 浏览器 1440/1024：顶部布局与截图一致，无横向溢出；导出/生成简报按钮高度 32px。
- 文档：spec v2.57.0（REQ-12/AC-14/AC-34 调整）、plan v3.88.0（筛选别名与看板周期口径）。

## 25. 补充：看板整页 1:1 与超级管理员（2026-12-04）

### 25.1 顶部栏

| 区域 | 处理 |
| --- | --- |
| 左侧 | 面包屑 `长三角产业数据库 > 产业数据看板`；第二行 `数据已同步 | <最新导入完成时间>` + `季度更新` 徽标（真实 `/global/data-sync-status`） |
| 右侧 | 搜索、角色胶囊（展示当前登录角色）、通知、用户信息、退出；**不迁移“重置演示数据”** |

### 25.2 超级管理员（用户裁决）

- 新增 `SUPER_ADMIN / 超级管理员`（第七类角色），拥有 17 项权限点；前端菜单与路由对其全部放行。
- 开发环境账号：`superadmin / 123456`（幂等种子脚本 `deploy/mysql/seed-super-admin.sql`）。
- 权限矩阵由 17×6 调整为 17×7；用户服务测试全绿。

### 25.3 看板整页还原

| 模块 | 处理 |
| --- | --- |
| 4 KPI | 岗位需求卡增加面积微图；技能卡 7 段渐变色柱；AI 协同卡改为进度条 + 岗位绝对数；企业卡保留城市/覆盖率 |
| 趋势卡 | 补充 Y 轴刻度、X 轴月份标签、卡片内近 12 月/近 3 年切换、`软件和信息技术产业 · 月度有效职位数` 副标题 |
| 技能排行 | 展示 8 条 |
| 区域对比 | 副标题带周期、`本地` 徽标与原型一致 |
| 中部卡 | `紧缺双向` 替换为 `新兴技能预警`（最多 4 条：技能/增速/课程覆盖率/预警等级） |
| 岗位明细 | 恢复 6 列：岗位名称（含岗位族）、需求量、同比、核心技能、紧缺指数、状态；底部说明更新 |
| AI 结构 | 去掉多余数据口径行，保留环形图 + 子类占比 + 同比提升 |

### 25.4 新增/调整接口

| 接口 | 说明 |
| --- | --- |
| `GET /api/v1/dashboard/emerging-warnings` | 新兴技能预警（增速≥15%，课程覆盖 100/0/null，最多 4 条） |
| `GET /api/v1/dashboard/job-details` | 返回增加 `jobFamily`、`shortageIndex`、`shortageStatus` |
| `GET /api/v1/admin/permission-matrix` | 角色数 6→7 |

计算口径（用户确认）：
- 紧缺指数 = 需求量分位×60% + 同比增速分位×40%（无同比时仅用需求分位；无差异时取中性 50）。
- 状态：≥80 紧缺、60~79 关注、<60 平稳。
- 技能预警：增速≥20% 且未覆盖=高预警；增速≥15% 且未覆盖=中预警。

### 25.5 验证

- 前端全量单测 328 通过；`npm run build` 通过。
- 后端 data-service 693、user-service 113 通过。
- 浏览器（superadmin）：顶栏同步时间/季度更新/角色胶囊正常；8 个菜单全部可见；岗位明细 5 行 6 列，紧缺指数与状态正常；当前数据下预警卡显式“暂无预警技能”。
- 文档：spec v2.58.0（七类角色、REQ-15/AC-19、REQ-35/AC-37）、plan v3.89.0（新接口与矩阵）。


## 26. 补充：全站 1:1 视觉复核（2026-12-04 用户要求「各页面样式一致，保留真实数据」）

用户裁决：**保留真实接口数据**（不做假数据填充）；**范围覆盖全部 11 个业务页 + 登录页**；本轮不跑测试，仅还原前端。

### 26.1 根因与全局修复

| 差异根因 | 处理 | 生效范围 |
| --- | --- | --- |
| 工程关闭了 Tailwind preflight，原型的输入框/标题/边框基线来自 preflight | `tailwind.config.js` 改回 `preflight: true`，删除 `index.css` 中补偿性的 `*` 边框基线与 `.app-page/.dashboard-page` 手工重置 | 全站 |
| 原型自定义样式类缺失（`brand-grid`/`glow-1`/`glow-2`/`fade-up`/`delay-*`/`field:focus-within`/`shake`/`draw-line`/`float-y`/`course-scroll`） | 按原型同名照搬到 `src/styles/index.css` | 登录页、全站图标与滚动条 |
| 旧全局 `input,select,textarea` 的 border/padding 与 14px body 字号与原型冲突 | 移除，改由 preflight + 各组件工具类决定 | 全站表单 |
| 顶栏状态行、侧栏底部状态卡在各页原型不同（CHROME 表） | 新增 `src/router/chrome.ts` 逐路由文案（状态/中部说明/徽标/底部卡标题与标签），`MainLayout.vue` 接入 | 全部 11 页壳层 |

### 26.2 逐页差异与修复

| 页面 | 修复内容 |
| --- | --- |
| 登录 `/login` | 补齐 `brand-grid` 网格肌理 + `glow-1/2` 光效 + `fade-up` 入场；密码可见性切换按钮（`i-eye-linear`）；「记住我」改为原型 18px 自定义勾选框；补「忘记密码？」链接；统计卡改为原型标签（岗位需求/技能标签/覆盖企业）并补「N 城」副行；右下说明卡替代原型的「演示账号」卡（不泄露账号）；底部文案改「产业人才智库项目组」；补移动端 Logo 块 |
| 参数配置 `/params` | 运行参数改为原型「两列标签在上 + 输入框」表单，底部「当前生效：…」+ 单个「提交参数变更」；变更记录改为 4 列表头（时间/参数/变更内容/复核人）；`ParamPanel.test.ts` 断言随交互同步 |
| 课程与技能点 `/courses` | 移除课程目录下方多出的「搜索」按钮（过滤本就是本地计算） |
| 其余 8 页 | 复核区块位置与高度，结构与原型一致，未改动结构；差异集中在真实数据稀疏与功能按钮数量 |

### 26.3 有意不迁移（非缺陷）

- `异常演示：无法计算/推断失败/基准缺失/恢复`（看板筛选条）——纯演示桩。
- `重置演示数据`、顶栏「演示角色切换」下拉——演示用，真实系统按 JWT 角色。
- 登录页「演示账号（admin/admin123…）」卡片——安全约束，改为登录说明。
- 载入示例数据、模拟 AI 失败等演示按钮。
- 导出类按钮数量多于原型（分析/建议/课程/导入）——真实导出能力，样式与原型一致。

### 26.4 复核证据

| 检查项 | 结果 |
| --- | --- |
| 构建 | `npm run build` 通过（214 模块，无错误） |
| 几何对齐 | 页面标题 `h2` 在原型与实现中同为 `x=256, y=117, 37.5px`；看板 KPI 区高度同为 172px；过滤条同为 54px |
| 逐页像素差（灰度平均差） | params 3.8 / review 4.6 / collect 5.3 / admin 5.9 / import 6.9 / quality 7.0 / courses 7.3 / suggestions 8.3 / analysis 10.3 / dashboard 11.1 / reports 12.7；差异集中于数字、图表与列表条数（真实数据稀疏） |
| 截图 | `.screenshots/compare/proto-*.png`（原型）与 `app-*.png`（实现），1440×900 全页 |

### 26.5 未执行项

- 按用户指令未运行 `mvn clean verify` 与 Playwright 全量门禁；如需回归，命令见 §23.3。

### 26.6 课程与技能点页下半部分重排（2026-12-04 用户截图核对）

用户口径：**下半部分按原型 7:5 并排；「课程大纲预览」模块不需要。**

| 项 | 改前 | 改后 |
| --- | --- | --- |
| 课程单元与课时结构 | 嵌在课程详情卡内部，整宽 | 独立为 `xl:col-span-7` 卡片，头部右侧补「YYYY 修订版」，底部「课程更新任务 / 最近记录」按原型 |
| 技能变化对课程更新提示 | 独立整宽区块，头部带分隔线与 `px-4` 内边距 | 改为同一栅格中的 `xl:col-span-5` 卡片，`p-4` 内边距、`py-2.5` 分隔行，按钮文案改「生成更新任务」 |
| 课程大纲预览 | 页尾独立整宽模块（表格：序号/教学单元/教学内容/学时）+ 课程详情「预览大纲」按钮 | **整块移除**（用户裁决，覆盖 spec AC-22 中“大纲预览”呈现方式）；导出能力保留在页头「导出大纲 PDF/Excel」 |
| 选择器 | `syllabus-preview`、`syllabus-preview-row-*`、`course-syllabus-export-*`、`course-preview-outline`、`course-update-open-inline` | 一并移除；`CoursesView.test.ts` 对应用例改为断言「选中课程后课程单元与课时结构、技能变化提示并排展示」 |

- 构建：`npm run build` 通过。
- 截图：`.screenshots/compare/app-courses-full.png`（1440×2200 全页）。

### 26.7 年度报告库与 AI 大模型配置重排（2026-12-04 用户截图核对）

用户口径：**只要布局，内容仍以项目自身数据为准。**

| 页面/区块 | 改前 | 改后 |
| --- | --- | --- |
| 报告与成果 · 年度报告库 | 头部带「状态」下拉筛选；行内右侧为「在线阅读」；元信息含报告编号 | 去掉状态下拉（保留标题 + N 份徽标）；行内右侧改「下载」（按报告格式请求导出流，失败显式提示）；元信息为「PDF · 大小 + 状态徽标」；标题点击仍可在线阅读；底部新增「进入报告归档中心」（滚动至成果台账） |
| 系统管理 · AI 大模型配置 | 头部无操作按钮；表格含「接入方式」列；新增模型表单常驻卡片底部；右列仅「模型用量（单模型下拉）+ 路由策略」两张卡 | 对齐原型：头部右侧「路由策略 / 新增模型」；表格列改「模型/服务商 · 本月调用（右对齐）· 状态 · 操作（配置/停用·启用/测试/删除）」；新增模型、路由策略、配额调整改为弹窗（垂直居中遮罩）；右列改「运行状态（主/备/触发条件/当前生效）+ 模型用量（总用量/总配额 + 各模型进度条 + 预警说明 + 调整配额按钮）」 |
| 数据获取 | 仅按选中模型读取配额 | `loadModels` 并行读取各模型当月配额，供「本月调用」列与「模型用量」卡共用；单个模型配额缺失时降级为 `—`，不阻塞列表 |

- 保留的 testid：`model-list`、`model-row`、`model-status`、`model-test-*`、`model-disable/enable-*`、`model-delete-*`、`model-name-input`、`model-submit`、`quota-panel`、`quota-model`、`quota-amount` 等全部保留；弹窗用 `v-show` 保证表单节点始终在 DOM 中。
- 测试同步：`ModelConfigPanel.test.ts` 的用量断言改为读卡片文本（千分位 `60,000` / `100,000` + `60.0%`）。
- 构建：`npm run build` 通过。
- 说明：当前数据库 `ai_model` 无记录，接口返回空列表，故模型表显示「暂无模型」、运行状态显示「未设置」、用量显示 0 —— 属真实数据，非遗留样式问题。

### 26.8 导入页：规范折叠、任务精简与识别说明常驻（2026-12-04 用户截图核对）

用户口径：导入规范默认 3 条、点击「查看字段映射说明」弹窗看全部；最近导入任务默认 3 条 + 「查看全部」，**搜索区保留**；最下面补字段识别说明，数据必须真实。

| 区块 | 改前 | 改后 |
| --- | --- | --- |
| 导入规范 | 5 条全展示；按钮点击后在右栏展开「字段识别说明」 | 默认展示 01–03 三条（余下 2 条保留在 DOM 中隐藏）；按钮改为打开「字段映射说明」弹窗：5 条规范全文 + 真实字段字典（`/imports/spec.fieldDictionary`，当前 33 项） |
| 最近导入任务 | 搜索/状态/查询 + 全量列表 + 刷新 | 标题右侧改「查看全部 / 收起」；保留搜索区（用户确认「所属」指搜索）；默认仅展示最近 3 条，展开后显示全部并限高滚动；时间改「今日/昨日 HH:mm」、条数加千分位；任务编码与「查看结果 / 继续确认映射 / 重试」等操作保留 |
| 字段识别说明 | 需点击按钮才加载显示 | 随页面加载即请求 `/imports/field-recognition`（当前 100% / 78.7% / 100%），常驻右栏底部；加载失败显式提示，不伪造数据 |

- 兼容性：条目改用 `v-show` 控制 3 条预览，节点始终在 DOM 中，既有 `task-row-*`、`view-result-*`、`resume-*`、`retry-*` 选择器不受影响。
- 测试同步：`ImportOverview.test.ts` 的 AC-82 用例改为「识别率常驻 + 弹窗展示全部规范与字段字典」。
- 构建：`npm run build` 通过；截图 `.screenshots/compare/app-import-full.png`、`app-import-mapping-modal.png`、`app-import-tasks-all.png`。

## 27. 补充：看板质量报告下载修复与子面板 1:1（2026-12-04）

### 27.1 缺陷修复：数据覆盖与质量「下载数据质量报告」点击无响应

| 项 | 内容 |
| --- | --- |
| 根因 | 卡片使用原生 `<a href="/api/v1/data/reports/data-quality">`，浏览器直接跳转不带 `Authorization`，网关返回 401；且相对地址未走带鉴权的 HTTP 客户端 |
| 修复 | 新增 `downloadDataQualityReport()`（`api/dashboard.ts`，GET `/data/reports/data-quality`，`responseType: blob`）；`BottomCards.vue` 改为 `@click.prevent` 触发带鉴权下载，生成 `data-quality-report-YYYY-MM-DD.csv`；下载中禁用并提示，失败显式展示错误 |
| 兼容 | 保留 `data-testid="quality-download"` 与 `href` 属性（既有测试断言不变），新增 `quality-download-error`；2026-12-04 补充审计后 `href` 由后端直链改为 `#`，避免中键/新标签打开绕过鉴权导致 401 |
| 验证 | Playwright 实际点击触发下载：`data-quality-report-2026-12-04.csv`，1,045 字节，表头「指标/数值/口径说明」，内容为真实统计 |

### 27.2 子面板 1:1 还原

| 区域 | 处理 |
| --- | --- |
| 导入向导 | 字段映射（文件条/匹配进度/映射表/行业确认/底部操作）、最近导入任务、清洗规则与台账、自动分析结果、导入完成页、校验结果面板 |
| 系统管理 | 账号列表与弹窗、权限矩阵 6×4 摘要 + 17×7 完整矩阵弹窗、技能标签表与课程映射、数据源配置、AI 模型配置、操作日志 |
| 新增独立页面 | `/collect` 数据采集与补录、`/params` 参数配置、`/review` 关键操作复核（用户 2026-12-04 裁决从 `/import`、`/admin` 拆出） |
| 其他 | 分析页关联矩阵/需求预测、建议生成弹窗、报告阅读弹窗、课程弹窗已核对；全局启用 Tailwind preflight 并复核全站 |

### 27.3 当前边界与未执行项

| 项 | 状态 | 说明 |
| --- | --- | --- |
| 参数配置提交 | 保持逐参数提交 | 沿用现有单参数复核接口，不改后端；与 §26.2 描述不同，以用户 2026-12-04 裁决为准 |
| 采集页统计卡 | 已新增 `GET /collect-tasks/stats` | 启用任务数/今日执行/补录记录取真实值；接口未就绪时显式显示 `—` |
| 数据源启停 | 已提供启用/停用 | 复用 `PUT /collect-tasks/{id}` 提交完整配置仅切换 enabled |
| 审计分页 | 已接入 | 后端 `/audit/logs`、`/audit/login-records` 已支持 page/size；页面新增上一页/下一页与总数 |
| 技能标签自动映射 | 导入分析阶段 AI 自动执行 | AI 置信度达阈值则写 MAPPED（map_method=AI）；失败/低置信保留 UNMAPPED；人工兜底面板默认 3 条 + 查看全部弹窗（可翻页、逐条校正） |
| 预测成功态 | 环境限制 | 本机无可用外部大模型，接口 503 显式失败 |
| 测试回归 | 仅构建 + 页面回归 | 按用户指令不跑全量测试 |

### 27.4 文档同步

- `plan.md` 升至 v3.90.0：新增 `/collect`、`/params`、`/review` 路由与 `/admin` 职能调整。
- `tasks.md` 新增「附录 D：2026-12-04 看板下载修复与子面板补齐」，登记 T359~T365（附录 B 的 316 条基线统计不并入）。
- 本节同时修正 §22.3 中「采集补录下线」「参数配置/复核并入 /admin」的过期结论（已被 2026-12-04 独立路由裁决覆盖）。
- 2026-12-04 用户最终裁决：预测在无可用大模型时保持显式 503 失败；AI 标签映射无模型时保持 `UNMAPPED` 并由人工兜底（不引入本地规则兜底）。
