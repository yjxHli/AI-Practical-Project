# E2E 运行手册与报告口径

- 版本：2026-12-07
- 适用：本机开发/验收环境的 Playwright 全量 E2E
- 依据：`constitution.md` v3.2、`AGENTS.md` v3.2、`spec.md`、`plan.md`

## 1. 结论先行：为什么需要“分组门禁”

29 条用例对 `data_db` 的初始状态要求互相冲突：

| 分组 | 对数据的要求 | 冲突点 |
| --- | --- | --- |
| M2 导入 | `job_record/import_task` 干净，首单重复数必须为 0 | 与 M4/M6 需要已有岗位数据冲突 |
| M3 打标 | 需要已有岗位与未映射标签 | 与 M2 的“干净库”冲突 |
| M4 看板 | 需要已有岗位与看板统计 | 与 M2 冲突 |
| M5 课程 | 产业标签只允许 `E2ECovered/E2EGrow`，覆盖率必须 50.0% | 与 M4/M6 的多标签数据冲突 |
| M6 建议/分析 | 需要 2026Q3 江苏数据与可分析建议 | 与 M2/M5 冲突 |

因此 **“一个共享库、一次 `npm run e2e` 全绿”在数据层面不可复现**；此前 29/29 是通过分条执行 + 分组清理/夹具实现的。可门禁的正确形态是：**分组隔离执行 + 分组夹具 + 统一汇总**，由 `scripts/e2e-gate.ps1` 编排。`npm run e2e` 仍保留，用于在已人工准备好的单一状态下运行。

## 2. 环境拓扑与端口

| 组件 | 端口 | 启停 |
| --- | --- | --- |
| 前端 | 5173 | `start-dev.ps1` / `npm --prefix frontend run dev` |
| gateway | 8080 | `start-dev.ps1` |
| user-service | 8081 | `start-dev.ps1` |
| ai-service | 8082 | `start-dev.ps1` |
| data-service | 8083 | `start-dev.ps1` |
| curriculum-service | 8084 | `start-dev.ps1` |
| MySQL | 3306 | 本机服务 |
| Redis | 6379 | `deploy/docker-compose.yml` |
| RocketMQ namesrv | 9876 | 同上 |
| Nacos | 8848 | 同上 |
| 模型桩 | 9999 | `node e2e/support/model-stub.js` |

启动命令：

```powershell
# 中间件（已运行时跳过）
docker compose -f deploy/docker-compose.yml up -d redis rocketmq-namesrv rocketmq-broker nacos
# 全栈（中间件就绪后）
powershell -ExecutionPolicy Bypass -File .\start-dev.ps1
```

## 3. 账号

| 用途 | 账号 | 说明 |
| --- | --- | --- |
| 管理员/默认 | `admin` / `123456` | M1/M4/导入/课程均可用 |
| 复核人 | `superadmin` / `123456` | M1-04/M1-02 复核 |
| 数据分析员 | `e2e_analyst` / `123456` | 开发库保留 |
| 专业负责人 | `e2e_leader` / `E2eLeader123` | M6 建议审阅 |

门禁脚本默认使用 `admin`；M6 如权限不足，用 `-Account e2e_leader -Password E2eLeader123` 单独执行。

## 4. 模型桩切换（默认桩，真实模型显式开启）

- 默认：桩监听 `127.0.0.1:9999`，ai-service 通过一条 `access_type=LOCAL` 的临时模型配置调用桩。
- 禁止手工修改 `ai_db.model_config#14` 作为长期方案。
- 真实模型：仅当显式传入 `-UseRealModel`，才使用已启用的真实模型（`deepseek-flash`, `modelId=14`），会产生真实外部请求与费用。
- 门禁脚本在结束时删除临时桩模型行，恢复原状。

## 5. 数据准备、隔离与恢复

### 5.1 分组夹具与账号

| 分组 | 用例 | 账号 | 夹具/清理 |
| --- | --- | --- | --- |
| m1 | M1-01~04 | admin / superadmin（复核） | 恢复基线 |
| m2-01 ~ m2-07 | 每条单独执行 | admin | `clean-import.sql` + 清打标幂等键 |
| m2-parse | T355-01~03 | admin | `clean-import.sql` + 清打标幂等键 |
| m2-ac99 | T358 | admin | `clean-import.sql` + 清打标幂等键 |
| m3-01 | M3-01 | e2e_analyst / 123456 | `clean-import.sql` + 清打标幂等键 |
| m3-02..06 | M3-02~06 | e2e_analyst / 123456 | 恢复基线 + 清打标幂等键；`E2E_RECORD_ID` 自动取首个有效岗位 |
| m4 | M4-01~04 | admin | 恢复基线 |
| m5 | M5-01 | admin | `m5-minimal-fixture.sql` |
| m6 | M6-01~03 | e2e_leader / E2eLeader123 | 恢复基线 + `m6-q3-fixture.sql` + 清建议与建议幂等键 |

> 账号必须按角色匹配：`SYS_ADMIN` 无 `TAG_MAINTAIN`/`SUGGESTION_REVIEW`，M3 必须用数据分析员、M6 必须用专业负责人，否则页面无标签列表/采纳按钮。

### 5.2 隔离与恢复规则
1. 门禁开始前用 `mysqldump` 备份 `data_db/curriculum_db/user_db/ai_db` 到 `logs/e2e-run/<stamp>/backup/`。
2. 每个分组开始前恢复 `data_db/curriculum_db/user_db`，保证同一起点。
3. 所有破坏性夹具仅在 `E2E_ALLOW_DESTRUCTIVE=1` 时执行（由门禁脚本设置）。
4. 门禁结束（含失败）恢复四个库并删除临时桩模型。
5. 全局 teardown 额外快照/恢复 `std_skill_tag`、`tag_change_log`、`adjustment_suggestion`，防止 M3-03/M6 污染共享字典（校验计数一致且无新增 E2E 标签）。

### 5.3 恢复校验

```powershell
# 标签字典计数应与备份一致
& 'D:\MySQL\MySQL Server 8.0\bin\mysql.exe' -uroot -p123456 -N -e "SELECT COUNT(*) FROM data_db.std_skill_tag;"
# 不应残留 E2E 夹具岗位
& 'D:\MySQL\MySQL Server 8.0\bin\mysql.exe' -uroot -p123456 -N -e "SELECT COUNT(*) FROM data_db.job_record WHERE source_channel IN ('E2E-M6');"
# 不应残留临时桩模型
& 'D:\MySQL\MySQL Server 8.0\bin\mysql.exe' -uroot -p123456 -N -e "SELECT COUNT(*) FROM ai_db.model_config WHERE model_name='e2e-stub';"
```

## 6. 执行命令

### 6.1 官方单次命令（需人工准备单一数据状态）

```powershell
$env:E2E_ENABLED='1'
$env:E2E_BASE_URL='http://localhost:5173'
$env:E2E_API_BASE='http://localhost:8080'
$env:E2E_ACCOUNT='admin'; $env:E2E_PASSWORD='123456'
npm run e2e
```

未设置 `E2E_ENABLED=1` 时全部用例显式跳过，**跳过不计为通过**。

### 6.2 推荐：分组门禁（可复现）

```powershell
# 全部分组；必要时自动启动全栈
powershell -ExecutionPolicy Bypass -File scripts/e2e-gate.ps1 -StartStack

# 只跑指定分组（逗号列表需整体加引号）
powershell -ExecutionPolicy Bypass -File scripts/e2e-gate.ps1 -Groups 'm2-03,m3-02..06,m6'

# 使用真实模型（显式，产生外部请求）
powershell -ExecutionPolicy Bypass -File scripts/e2e-gate.ps1 -UseRealModel

# 重试（默认 0；M6 同日编号缺陷修复前不要对 m6 开重试）
powershell -ExecutionPolicy Bypass -File scripts/e2e-gate.ps1 -Retries 1
```

产物：`logs/e2e-run/<stamp>/<group>/html-report`、`artifacts/`、`run.log`，以及 `summary.md`。

## 7. 报告口径定义（强制）

| 指标 | 定义 |
| --- | --- |
| 用例数 | Playwright 收集到的唯一 `test()` 数量；当前 29 |
| 执行次数 | 一条用例被实际调度的次数，含首次与重试 |
| 失败尝试 | 任一次执行结果为 failed 的次数（含重试中失败） |
| 重试次数 | 首次失败后再次执行的次数 |
| 稳定失败 | 重试后仍失败，或未重试即失败的用例数 |
| 环境阻塞 | 依赖未就绪导致无法执行（不计通过，不计稳定失败） |
| 通过口径 | 仅当用例首次执行即通过；重试通过必须单独标注“flaky” |

门禁脚本输出 `summary.md` 时须同时列出：用例数、执行次数、失败尝试、重试次数、稳定失败、环境阻塞。

## 8. 常见故障

| 现象 | 排查 |
| --- | --- |
| 全部 skipped | 未设置 `E2E_ENABLED=1` |
| 登录后立刻回登录页 | 账号/密码或 user-service 未启动 |
| 结果面板一直“标注进行中” | ai-service 未载入模型或桩未启动（9999） |
| 生成建议 `ADJ-*` 冲突 | 未清 `adjustment_suggestion` 或 `mq:idempotent:suggestion-*` |
| 打标任务一直被幂等丢弃 | 未清 `mq:idempotent:ai-tagging-*` |
| M5 覆盖率不是 50.0% | 未使用 M5 最小夹具，产业标签分母被污染 |
| M6 分析无数据 | 未植入 2026Q3 江苏夹具 |

## 9. 已验证基线（2026-12-07）

命令：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/e2e-gate.ps1 -StartStack
```

结果：15 个分组、**29 条用例全部首次通过，0 重试、0 失败**，总耗时约 4 分 21 秒（不含全栈启动）。
产物：`logs/e2e-run/20261207-111247/`（含 `summary.md`、每组 `html-report`、`artifacts`、`run.log`）。
结束后数据库已恢复到门禁前：`job_record=469`、无 `e2e-stub`、无 `e2e_bak_*`、无 `E2E-M6` 夹具残留。

## 10. 变更记录

| 日期 | 变更 |
| --- | --- |
| 2026-12-07 | 初版：明确单库冲突、分组门禁、报告口径、模型桩切换与恢复校验 |
| 2026-12-07 | 落地 15 分组、按角色分账号、默认关闭重试；完成 29/29 基线 |
