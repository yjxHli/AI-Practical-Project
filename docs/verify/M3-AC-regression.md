# M3 异步打标 / 标签治理 / 数据质量 AC 回归记录（T149）

- 任务：`tasks.md#T149`（Phase 3 / M3 端到端冒烟与 AC 回归）
- 依据：`spec.md` v2.24.0、`plan.md` v3.21.1
- 记录日期：2026-12-01（真实全栈复跑；历史记录 2026-11-29 为 BLOCKED）
- 脚本：`e2e/m3-tagging.spec.ts`
- **总体结论：脚本内 6 条用例全部通过（M3-01~M3-06）**；环境为真实 MySQL/Redis/RocketMQ/Nacos + 全栈服务 + 前端，AI 使用本地模型桩。

---

## 1. 执行环境与命令

| 项 | 值 |
| --- | --- |
| 数据库 | MySQL 8 本机，`data_db` / `user_db` / `ai_db` / `curriculum_db` |
| 中间件 | Redis、RocketMQ（localhost:9876）、Nacos（localhost:8848） |
| 服务 | gateway 8080、user-service 8081、ai-service 8082、data-service 8083、curriculum-service 8084、前端 5173 |
| 账号 | `e2e_analyst/123456`；M3-05 使用 `E2E_RECORD_ID=295`（真实岗位记录主键） |
| 前置数据 | M3-01 先导入样例批次并等待打标完成；M3-04 依赖未映射 `tag_mapping`；M3-03 需不少于两个标准标签 |

```powershell
$env:E2E_ENABLED='1'; $env:E2E_BASE_URL='http://localhost:5173'
$env:E2E_ACCOUNT='e2e_analyst'; $env:E2E_PASSWORD='123456'
npx playwright test e2e/m3-tagging.spec.ts -g "M3-01" --reporter=line
# M3-05 额外设置：$env:E2E_RECORD_ID='295'
```

## 2. 本轮执行结果（2026-12-01）

| 用例 | 结果 | 耗时 | 备注 |
| --- | --- | --- | --- |
| M3-01 导入→异步打标→结果面板质量指标与任务列表（AC-57/58/INV-09） | PASS | 15.9s | 任务列表首行“已完成”，结果面板指标非“标注进行中” |
| M3-02 标签列表搜索/筛选 + 新建“工具”类标签即刻生效（AC-08） | PASS | 4.0s | 修复 `SkillTagMapper.findBaseline` SQL 语法错误后通过 |
| M3-03 合并标签：指定保留标签并记录版本（AC-67） | PASS | 3.7s | 合并成功后版本记录可见 |
| M3-04 映射校正：未映射显式展示、校正生效、校正记录可见（AC-09/10/INV-03） | PASS | 3.5s | “未映射”标签可校正并留痕 |
| M3-05 数据质量管理：编辑/重复标记/岗位族校正并提示审计留痕（AC-59/13） | PASS | 3.4s | 修复 `JobRecordMapper.QualityRow` 构造参数类型不匹配后通过 |
| M3-06 不变量界面证据：AI 标记不可改 + 原始标签保留 + 三类标签（INV-03/04/AC-11） | PASS | 16.0s | `dq-ai-readonly` 显示“不可人工修改”，标签类型含三类 |

## 3. AC 回归记录

| AC | 场景 | 脚本用例 | 状态 | 说明 |
| --- | --- | --- | --- | --- |
| AC-08 | 新建“工具”类标签即刻生效并可检索 | M3-02 | PASS | 新建后列表即时出现 |
| AC-09 | 原始/抽取标签保留入库并自动映射（INV-03） | M3-04 | PASS | 未映射标签显式展示 |
| AC-10 | 未映射显式标记；人工校正生效并保留校正记录 | M3-04 | PASS | 校正后 `mapping-record` 可见 |
| AC-11 | 抽取产出技能/工具/工程能力三类标签 | M3-06 | PASS | 标签表单类型含三类 |
| AC-12 | AI 不可用显式报错、可重新发起（INV-07） | — | 间接覆盖 | 重试接口单测覆盖；E2E 未注入 AI 故障 |
| AC-13 | 岗位族人工校正以人工为准；未打标不计入有效职位（INV-02） | M3-05 | PASS | 校正提示“以人工结果为准” |
| AC-57 | 打标完成后的抽取/映射/协同/软数智云/岗位族结果与分析指标可见 | M3-01 | PASS | 批次完成后结果面板指标可读 |
| AC-58 | 任务管理区本周统计/今日处理/最近任务与搜索一致 | M3-01 | PASS | 任务列表状态与搜索可用 |
| AC-59 | 取消重复标记后重新进入统计；编辑/重复标记记入操作日志 | M3-05 | PASS | 编辑/重复标记/岗位族校正均提示审计 |
| AC-67 | 同义词合并生效并记录版本 | M3-03 | PASS | 合并成功且版本记录可见 |
| AC-84 | 打标过程中 AI 调用失败显式暴露、不伪造成功 | — | 间接覆盖 | `TaggingRetryServiceTest`；E2E 未构造失败批次 |
| AC-85 | 未完成打标：计入岗位需求总量，不计入有效职位等 | — | 间接覆盖 | 看板统计已有单测覆盖；本轮 E2E 未断言 |

## 4. 不变量人工核对记录

| 不变量 | 核对结论 | 证据 |
| --- | --- | --- |
| INV-03 原始标签/抽取标签保留、校正只改映射 | E2E M3-04 校正后原文保留；代码仅更新 `tag_mapping` | M3-04 + `TagMappingServiceTest` |
| INV-04 AI 协同/软数智云标记无写入口 | E2E M3-06：页面只读、无编辑控件 | M3-06 + `JobFamilyCorrectionTest` |
| INV-09 打标完成前不计入依赖标注结果的统计 | E2E M3-01：完成前显示“标注进行中”，完成后显示数值 | M3-01 |

## 5. 本轮发现并修复的缺陷

| 缺陷 | 位置 | 修复 | 验证 |
| --- | --- | --- | --- |
| 标签列表/映射校正接口报“系统繁忙”（SQL 语法错误 `;= '2025-12-01'`） | `SkillTagMapper.findBaseline` | 将注解 SQL 包裹 `<script>` 以正确反解 `&gt;=` | M3-02、M3-04 PASS |
| 数据质量编辑/重复标记 500（`QualityRow` 构造器找不到 `(Long,Boolean,Long,String,String)`） | `JobRecordMapper` | `@Arg duplicate_flag` 改为 `boolean.class` | M3-05 PASS |
| 月度需求查询同类类型不匹配 | `JobRecordMapper.findMonthlyDemand` | `@Arg demand` 改为 `long.class` | M6-02 预测 Tab PASS |

## 6. 已知缺口

1. **AC-12/AC-84 AI 失败注入**：需可控故障桩，本轮未构造。
2. **AC-85 看板口径**：本轮未在该页断言，已有单测覆盖。
3. **M3 用例数据依赖**：M3-03 会合并标准标签（破坏性），建议独立环境或执行前恢复字典。
4. **浏览器依赖**：复用系统 Chrome（`channel: chrome`）。

## 7. 变更记录

| 日期 | 变更 | 结论 |
| --- | --- | --- |
| 2026-11-29 | 创建记录；交付脚本 | BLOCKED |
| 2026-12-01 | 真实全栈逐条复跑 M3-01~M3-06；修复标签基线 SQL 与岗位记录构造参数缺陷 | **6/6 PASS** |
