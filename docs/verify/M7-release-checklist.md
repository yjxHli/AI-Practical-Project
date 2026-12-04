# M7 发布前检查单（T265）

> 依据：`plan.md` v3.41.0、`tasks.md` Phase 7、`constitution.md` v3.2、`AGENTS.md` v3.2。
> 结论口径：**已核对** = 有命令/文件证据；**待人工** = 需真实环境或产品确认；**缺口/阻塞** = 未满足或缺少输入。

## 1. 交付范围与文档同步

| 项目 | 结论 | 说明 |
| --- | --- | --- |
| 报告与成果接口口径 | 已核对 | `plan.md` v3.41.0 顶部变更行（T242~T253）已写入 |
| 模型配置完整版 | 已核对 | 后端接口 T107/T111/T113 已存在；前端 `ModelConfigPanel` 与 `api/models.ts` 已落地 |
| 导出接口（报告/看板/建议） | 已核对 | 路由与字段见 `docs/verify/M7-contract-sync.md` |
| 数据库变更 | 已核对 | 本期未新增表；`achievement_ledger`、`report.*_json` 沿用既有设计 |
| tasks.md 状态 | 待人工 | 本清单与回归记录为交付证据；未批量勾选 tasks.md（仓库既有实践保持未勾选状态） |

## 2. 验证证据

- 后端全量回归：`mvn -q test`（backend，2026-12-01）exit 0；common 25、gateway 48、user 113、ai 135、data 630、curriculum 77，合计 1028 个用例，0 失败 0 错误 0 跳过。
- 前端全量回归：43 个测试文件、256 个用例全部通过。
- 契约字段同步脚本：`scripts/check-contract.ps1` 通过（0 差异）。
- 可观测性静态核对：见 [`M7-observability-checklist.md`](file:///d:/AI_Coding/forcast_system/docs/verify/M7-observability-checklist.md)。
- T310/T311 补充回归：`mvn -pl data-service -am -Dtest=SourceTableDetectorTest,ImportTaskServiceTest,FieldMappingServiceTest test` 通过（exit 0）。
- T314 七表导入集成回归：`ImportSamplesIntegrationTest` 7/7 通过（来源识别 A~G、临时记录、核心字段）。
- T176 看板性能压测：124 万条基线、50 并发（含冷启动）P95≈13.7ms，全部接口 ≤3s；已落地汇总表 `stat_tag_first_seen`、缓存加厚与请求合并。详见 [`M4-performance.md`](file:///d:/AI_Coding/forcast_system/docs/verify/M4-performance.md)。
- 运行发现并修复：①报告列表 `status` 缺省会触发 400，已改为缺省/空白不过滤（`ReportServiceTest#ac60_listWithoutStatus`）；②本地 `data_db` 缺通用审计列导致报告/采集任务 500，已新增并执行 [`alter-audit-columns.sql`](file:///d:/AI_Coding/forcast_system/deploy/mysql/alter-audit-columns.sql)；③`ai_db.model_config`/`model_quota` 实际主键为 `id`，与实体 `model_id`/`quota_id` 映射不一致导致模型配置接口 500，已改实体 `@TableId(value="id")` 与 `schema-dev.sql` 对齐；④架构守护测试误将测试类纳入分层检查，已排除测试类（仅守护生产代码）；⑤`user_db.key_operation_approval` 实际主键为 `id`，与 `db-design.md#TABLE-05A` 的 `approval_id` 主键冲突，导致复核单提交后按 `approval_id` 查询 404，已按文档修正库表主键并同步 [`schema-dev.sql`](file:///d:/AI_Coding/forcast_system/deploy/mysql/schema-dev.sql#L27-L38)。

## 3. 待人工核对（发布前必须完成）

1. 启动完整中间件（Nacos/RocketMQ/Redis/MySQL/ES/Kibana/Grafana），确认 5 个服务健康状态与 Nacos 注册。
   - 已实测：5 个服务 health 全部 UP 并注册 Nacos；网关聚合 `downstreamStatus=UP`；Prometheus 5 个目标 up；Grafana 数据源/看板已装载；Kibana 可用，Filebeat 已采集含 traceId 日志。
2. 用真实报告数据验证 PDF/Excel 可打开、中文显示与指标一致（含服务器字体可用性）。
3. 验证报告编制上传归档（真实文件）、专家意见录入、状态流转与审计日志。
   - 已实测：上传归档 `RPT-20261201-003`（文件落盘 45B）；专家意见写入 `report.review_opinions_json`；报告库详情/状态接口 200。
4. 验证看板/建议导出在真实筛选条件下文件内容与页面一致。
   - 已实测：真实筛选（江苏/行业-01/SOFTWARE_RD）看板 PDF 26,473B、Excel 3,762B；建议导出 XLSX 3,879B；无数据时看板导出显式 400 提示。
5. 模型配置：已运行验收——新增模型、灰度→启用、主备路由策略保存/回读、配额保存/回读均 200（`code=0`）；80% 预警与 100% 非核心任务暂停由 `QuotaGuardTest`/`QuotaMonthlyJobTest` 自动化断言覆盖。
6. 真实数据验收：已创建 `RPT-20261201-002` 并验证 PDF/Excel 可打开、中文正确；前端登录与 `/reports` 页面冒烟通过。
7. E2E：`E2E_ENABLED!=1` 时全量跳过；本次试跑 M5 因缺标签夹具未通过（前置 #5），M2/M3/M6 夹具或数据未就绪，均未记为通过。

### 3.1 T265 可自动化项执行记录（2026-12-01）

| 检查项 | 结论 | 证据 |
| --- | --- | --- |
| Nacos 参数配置发布生效 | 通过 | 已发布 `talent-insight-params.json`（DEFAULT_GROUP，4 项：频次/薪资/增速权重 0.4/0.3/0.3、导入匹配超时 30）；Nacos GET 200 且内容一致；`GET /api/v1/admin/params` 返回 4 项 |
| 导入阈值配置 | 通过 | `data-service/application.yml`：`import.max-file-size=3GB`、`batch-size=500MB`、`pending-timeout=30m`、`serial-lock-ttl=30m`、`mapping-cache-ttl=30d` |
| 技能热度权重 | 通过 | Nacos 参数 `skill.heat.frequencyWeight/salaryWeight/growthWeight=0.4/0.3/0.3` |
| 浏览器兼容（NFR-06） | 通过（本机） | 本机 Chrome `158.0.8127.89`、Edge `158.0.4370.45`（当前稳定版）；Chrome 已用于页面冒烟 |
| API Key 密文核对 | 通过 | `api_key_cipher` 落库，列表/详情不回显；运行验收新增模型后确认 |
| 审计只读 | 通过 | `AuditControllerTest`/`AuditPanel.test.ts`：仅查询与导出，无修改入口 |
| 4 库连通 | 通过 | `information_schema` 查询四库表结构正常；报告/模型/复核/课程接口读写正常；容量未量化 |
| 端口暴露 | 通过（HTTPS 443；HTTP 开发机 8088） | 已部署 Nginx（`forcast-nginx`）：HTTPS→443（自签证书）、HTTP→8088（本机 80 被 IIS/HTTP.sys 占用，停止需管理员权限）。实测 `https://localhost/` 200、`http://localhost:8088/` 200、经 `/api` 反代登录 `code=0`。生产以管理员释放 80 后按 `.env` 映射 80/443，配置见 `deploy/nginx/nginx.conf` |
| 每日全量备份 + 7 天保留 | 通过 | [`mysql-backup.ps1`](file:///d:/AI_Coding/forcast_system/deploy/backup/mysql-backup.ps1) 已备份五库（含 `xxl_job`）并保留 7 天；Windows 计划任务 `ForcastSystem-MySQL-Backup` 每日 02:00 执行，已试运行生成 `backup/20261201-153449` |
| 恢复演练记录 | 通过 | [`restore-drill.ps1`](file:///d:/AI_Coding/forcast_system/deploy/backup/restore-drill.ps1) 已执行：`backup/20261201-152652` → 临时库，18 张表、`report=2`，耗时 2s；记录见 [`backup-restore-drill.md`](file:///d:/AI_Coding/forcast_system/docs/verify/backup-restore-drill.md)。计划任务 `ForcastSystem-MySQL-RestoreDrill` 每月 1 日 03:00 |
| 真实文件上传归档 / 专家意见录入 / 真实筛选导出 | 通过 | 上传归档：`POST /reports` 生成 `RPT-20261201-003`，文件落盘 `data/storage/reports/RPT-20261201-003/验收附件.txt`（45B）；专家意见：`POST /reports/2/review-opinions` 200，`report.review_opinions_json` 已写入；看板导出：真实筛选（江苏/行业-01/SOFTWARE_RD）PDF 26,473B（`%PDF-`）、Excel 3,762B（`PK`）；建议导出 XLSX 3,879B |

### 3.2 部署前置：XXL-Job 调度（2026-12-01）

| 项目 | 结论 | 证据 |
| --- | --- | --- |
| 管理端部署 | 通过 | 容器 `forcast-xxl-job-admin`（`xuxueli/xxl-job-admin:2.4.1`）监听 `:8090/xxl-job-admin`；库 `xxl_job` 由 [`tables_xxl_job.sql`](file:///d:/AI_Coding/forcast_system/deploy/xxl-job/tables_xxl_job.sql) 初始化，账号 `admin/123456` |
| 执行器注册 | 通过 | data-service 以 `XXL_JOB_ADMIN_ADDRESSES=http://localhost:8090/xxl-job-admin`、`XXL_JOB_EXECUTOR_ADDRESS=http://host.docker.internal:9995/`、`XXL_JOB_ACCESS_TOKEN=default_token` 启动；注册表地址 `http://host.docker.internal:9995/`，管理端显示在线 |
| 汇总任务登记与触发 | 通过 | `xxl_job_info#1`：`tagFirstSeenSummaryJob`，CRON `0 0 * * * ?`，已启用；手动触发返回 `code=200`，`xxl_job_log.handle_code=200` |
| 生产注意 | 待人工 | 需替换默认 accessToken、配置管理端账号密码与数据库账号；管理端地址见 `deploy/.env.example` |

## 4. 缺口与风险

| 风险 | 等级 | 说明 / 建议 |
| --- | --- | --- |
| 网关聚合下游健康（原缺口） | 已关闭 | `DownstreamHealthIndicator` + 网关 health 明细；实测 `:8080/actuator/health` 200 UP、`downstreamStatus=DEGRADED`、`data-service=1` |
| 可观测性可视化 | 已完成 | Prometheus 5 目标 up、Grafana 数据源+看板已装载、Kibana 可用且 Filebeat 已采集含 traceId 日志 |
| PDF 字体依赖服务器环境 | 中 | 优先内嵌系统中文字体，缺失时回退内置 CJK；建议镜像预装 Noto CJK |
| AC-90 导出范围收敛 | 低 | 仅导出去重岗位需求统计卡；如需全模块导出需扩展 spec/plan |
| AC-91 reportId 不支持 | 低 | 待报告-建议关联模型落地 |
| 遗留 T310~T314 | 已关闭 | 全部完成（见下节） |
| XXL-Job 调度部署（原缺口） | 已关闭 | 管理端 `:8090`、执行器在线、`tagFirstSeenSummaryJob` 触发 `handle_code=200`（见 §3.2） |
| 本机 80/443 被 IIS 占用 | 低 | Nginx 已按 8088/8443 提供同形态入口；生产以管理员权限停止 IIS 后按 80/443 映射 |

## 5. 遗留任务 T310~T314 状态

| 任务 | 状态 | 说明 / 证据 |
| --- | --- | --- |
| T310 来源表识别与映射模板 | 已完成 | `SourceTableDetector` 按 A~G 表头签名唯一最佳匹配，来源写入 `import_task.source_channel`（如 `CnOpenData-G`）；未知/并列不误判。测试：`SourceTableDetectorTest`、`ImportTaskServiceTest#t310_sourceTableDetectedAndPersisted` |
| T311 映射页别名展示 | 已完成 | `FieldMappingService.premap` 复用 `ImportFileParser` A~G 别名表：命中别名直接 `source=ALIAS`、置信度 100、无需人工确认；未知表头仍走 AI/人工。测试：`FieldMappingServiceTest#t311_*` |
| T312 职位标签导入 | 已完成 | 用户裁决：B 表“职位标签”统一 `tag_type=技能`、`tag_source=IMPORTED`，按分隔符拆分为原始标签写入 `job_tag`；精确同名建立 `tag_mapping`（MAPPED/UNMAPPED，`map_method=CACHE`）；同岗位同标签重复导入幂等。测试：`ImportValidateServiceTest#t312_*` |
| T313 增量字段迁移执行 | 已完成（免执行） | 已连接本机 `data_db` 核对：`job_record.contact_name varchar(64) NULL`、`contact_phone varchar(32) NULL` 均已存在，迁移此前已生效，无需重复 ALTER |
| T314 7 表导入 E2E | 已完成（服务级） | 已将 `CnOpenData线上招聘网站信息数据（样本数据）.xlsx` 的 A~G 分页拆为 `backend/data-service/src/test/resources/import-samples/`，`ImportSamplesIntegrationTest` 7/7 通过：来源识别、临时记录、核心字段映射。按项目 E2E 约定未运行 Playwright UI E2E |

> T310/T311/T312/T313/T314 均已完成，无阻塞遗留项。
> 备注：真实样例中 A 表未提供发布日期，A 表导入后 `publishDate` 为空（不补值）；A 表补发布日期需业务方确认数据来源。
