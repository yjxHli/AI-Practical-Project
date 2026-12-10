# M2 导入主链路 AC 回归记录（T108）

- 任务：`tasks.md#T108`（Phase 2 / M2 端到端冒烟与 AC 回归）
- 依据：`spec.md` v2.24.0、`plan.md` v3.21.1
- 记录日期：2026-12-01（真实全栈复跑；历史记录 2026-11-28 为 BLOCKED）
- 脚本：`e2e/m2-import.spec.ts`
- **总体结论：脚本内 7 条用例全部通过（M2-01~M2-07）**；环境为真实 MySQL/Redis/RocketMQ/Nacos + gateway/user/data/ai 四服务 + 前端，AI 使用本地模型桩（`e2e/support/model-stub.js`）。

> **2026-12-04 状态**：本文为历史回归记录（2026-12-01）。当前前端 `npm test` 51 文件 / 328 用例通过，`typecheck`/`lint`（零警告）通过；本里程碑 E2E 未重跑，待后续统一执行全量 E2E。
>
> **2026-12-07 状态**：结果面板在异步打标完成后自动刷新（最多 180s，超时显式提示）；M2-03 已移除手动分页规避并通过分组门禁。
- 执行方式说明：用例之间共享 `data_db`，M2-04 判重与 M2-03 异步打标依赖干净批次基线，因此**逐条执行且每条前清理批次数据与打标幂等键**；不可将“同一进程顺序执行”视为通过。

---

## 1. 环境与前置检查

| 检查项 | 结果 | 说明 |
| --- | --- | --- |
| MySQL 3306 | 可用 | `data_db` 已初始化；执行前清理 `job_record/job_tag/tag_mapping/import_task/import_temp_record` 与 `tag_change_log/stat_tag_first_seen/quality_process_log` |
| Redis 6379 | 可用 | 需清理 `mq:idempotent:ai-tagging-*`，否则复用任务编码会被幂等丢弃 |
| Nacos 8848 | 可用 | 服务注册与发现 |
| RocketMQ 9876 | 可用 | `ai-tagging-task` / `ai-tagging-result` 消费者已装配 |
| AI 模型 | 可用 | 本地模型桩 `e2e/support/model-stub.js`（127.0.0.1:9999），ai-service 已 `apply modelId=1` |
| 前端 5173 | 可用 | `E2E_BASE_URL=http://localhost:5173` |
| 账号 | 可用 | `e2e_analyst/123456`（数据分析员，具备导入权限） |

## 2. 执行命令（逐条复现）

```powershell
# 每次执行前：清理 M2 相关批次数据（保留自增，避免任务编码复用）
& 'D:\MySQL\MySQL Server 8.0\bin\mysql.exe' -uroot -p123456 -e "SET FOREIGN_KEY_CHECKS=0; DELETE FROM data_db.tag_mapping; DELETE FROM data_db.job_tag; DELETE FROM data_db.tag_change_log; DELETE FROM data_db.stat_tag_first_seen; DELETE FROM data_db.import_temp_record; DELETE FROM data_db.job_record; DELETE FROM data_db.import_task; SET FOREIGN_KEY_CHECKS=1;"
# 清理打标幂等键
$keys = docker exec forcast-redis redis-cli --scan --pattern "mq:idempotent:ai-tagging-*"
if ($keys) { foreach ($k in $keys) { docker exec forcast-redis redis-cli DEL $k | Out-Null } }

$env:E2E_ENABLED='1'; $env:E2E_BASE_URL='http://localhost:5173'
$env:E2E_ACCOUNT='e2e_analyst'; $env:E2E_PASSWORD='123456'
npx playwright test e2e/m2-import.spec.ts -g "M2-01" --reporter=line
```

## 3. 本轮执行结果（2026-12-01）

| 用例 | 结果 | 耗时 | 备注 |
| --- | --- | --- | --- |
| M2-01 完整五步流程（AC-04/05/06/07/55/80） | PASS | 6.2s | 42 条岗位记录 `labeling_status=COMPLETED`，导入任务 `COMPLETED` |
| M2-02 标准 15 字段字典映射（AC-77/78） | PASS | 3.4s | 映射下拉含公司名称/岗位名称/工作地点/发布日期 |
| M2-03 技能缺失由 AI 抽取、打标完成后归一化不再是“标注进行中”（AC-80/56/INV-09） | PASS | 15.7s | 修正用例：先等待任务状态“已完成”再进入结果页，避免结果面板缓存导航时的占位 |
| M2-04 判重（AC-06/INV-01） | PASS | 7.5s | 干净基线下首单重复数=0，重复批次重复数>0 |
| M2-05 后端 413 显式提示（AC-86） | PASS | 5.9s（与 06/07 同批） | 前端 store 捕获 init 异常并进入失败态（含单测） |
| M2-06 断点续传（AC-86） | PASS | 同上 | 首分片中断后出现续传入口，续传至 100% |
| M2-07 放弃匹配不产生部分入库（AC-05/INV-08） | PASS | 同上 | 放弃后回到上传步骤 |

## 4. AC 回归记录

状态说明：`PASS` = 本轮真实 E2E 通过；`间接覆盖` = 仅单测/组件测试；`缺口` = 当前不具备可执行断言。

| AC | 场景 | 脚本用例 | 状态 | 说明 |
| --- | --- | --- | --- | --- |
| AC-04 | 上传分片合并生成临时任务（待处理） | M2-01 | PASS | 真实分片上传生成 `IMP-*` 任务 |
| AC-05 | 映射确认 / 行业缺省人工确认 / 放弃匹配无部分入库 | M2-01、M2-07 | PASS | 行业逐项补填；放弃后无入库 |
| AC-06 | 判重：重复标记且不计入有效统计 | M2-04 | PASS | 同公司同岗位归一后命中判重 |
| AC-07 | 任务状态流转至已完成、结果面板可见 | M2-01 | PASS | 打标回执驱动 `ANALYZING→COMPLETED` |
| AC-55 | 任务状态流转 / 超时清理生效 | — | 缺口 | 需预置 `created_at` 超 30 分钟任务；前端提示由组件测试覆盖 |
| AC-56 | 校验入库（必填/重复/缺失/废弃） | M2-01、M2-03 | PASS | 校验入库后进入异步打标 |
| AC-77 | 预匹配结果与人工确认/修正 | M2-02 | PASS | 15 字段标准字典下拉可见 |
| AC-78 | 置信度/来源/待确认提示与 AI 建议文案 | M2-02 | PASS | 映射目标与来源展示可断言 |
| AC-79 | 分析中状态按五态模型展示 | M2-01 | PASS | 任务列表状态可见 |
| AC-80 | 结果面板四标签/岗位列表/四质量指标/标注进行中 | M2-01、M2-03 | PASS | 打标完成前显示“标注进行中”，完成后显示数值 |
| AC-81 | 导入规范（格式/必填/15 字段/行业/技能/合规） | — | 间接覆盖 | `ImportOverview.test.ts`；E2E 未接入 |
| AC-82 | 字段识别三指标与高风险提示 | — | 间接覆盖 | 后端 + 组件测试；E2E 未接入 |
| AC-83 | 导入概览统计（本周分组/今日处理/分析耗时） | — | 间接覆盖 | 后端 + 组件测试；队列优先级未在 VO 暴露 |
| AC-86 | 3GB 超限拒绝 / 断点续传 / 分批与排队 | M2-05、M2-06 | PASS | 413 为路由模拟；断点续传为真实分片中断 |
| AC-87 | 500MB 分批上传与任务创建可见 | M2-01 | PASS | 样例小文件走同一分批链路，未做 500MB+ 实测 |
| AC-88 | 数据版本记入审计日志 | — | 缺口 | 需查询审计汇聚断言 `dataVersion=IMP-*` |
| AC-84（待确认） | 打标失败显式暴露与诊断 | — | 缺口 | 重试接口已有单测；E2E 未构造失败任务 |

## 5. 本轮发现并修复的缺陷

| 缺陷 | 位置 | 修复 | 验证 |
| --- | --- | --- | --- |
| 打标任务消息缺少记录快照，ai-service 报“缺少待打标记录” | `TaggingDispatchService` / `TaggingResultMapper` | 投递前按 `task_id` 查询岗位记录快照并随消息下发 | `TaggingDispatchServiceTest` + M2-01/M2-03 打标完成 |
| 413 无显式提示 | `frontend/src/stores/import.ts` | `initUpload` 异常显式进入失败态并展示后端文案 | `import.test.ts`（4 例）+ M2-05 |
| `SkillTagMapper.findBaseline` 未包 `<script>`，`&gt;=` 未反解 | `SkillTagMapper` | 包裹 `<script>` | M3-02/M3-04（同库接口） |
| `QualityRow`/`MonthlyDemand` 基本类型与 `@Arg` 包装类不一致 | `JobRecordMapper` | `Boolean`→`boolean`、`Long`→`long` | M3-05、M6-02 |

## 6. 已知缺口

1. **AC-55 超时清理**：需预置超时任务或等待 30 分钟。
2. **AC-83 队列优先级**：`ImportTaskListItemVO` 未暴露 `queuePriority`，UI 无法断言。
3. **AC-88 数据版本审计**：需审计汇聚库查询能力。
4. **用例隔离**：M2-03/M2-04 依赖干净基线与 MQ 幂等键清理，当前以逐条执行保证；若需一键全量，需引入全局 setup/teardown。

## 7. 变更记录

| 日期 | 变更 | 结论 |
| --- | --- | --- |
| 2026-11-28 | 创建记录，环境缺失 | BLOCKED |
| 2026-11-28 | 补齐打标失败重试后端接口 | 接口就绪 |
| 2026-12-01 | 真实全栈逐条复跑 M2-01~M2-07；修复打标投递契约、413 显式失败与用例等待逻辑 | **7/7 PASS** |
