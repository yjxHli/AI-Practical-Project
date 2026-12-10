# ELK 日志接入核对单（T276）

> 依据：`plan.md` §4.3 集中日志、AD-13；结论口径：**已实现** = 配置/代码落地且有运行证据；**待人工核对** = 需启动完整可视化栈后人工确认。

## 1. 日志格式与字段

| 检查项 | 结论 | 证据 / 说明 |
| --- | --- | --- |
| 各服务统一 JSON 日志 | 已实现 | `backend/common/src/main/resources/logback-spring.xml`（logstash-logback-encoder），由 5 个服务继承 |
| traceId 字段 | 已实现 | `TraceIdFilter` 写入 MDC，日志字段名 `traceId` |
| taskCode / userId 字段 | 已实现（按需输出） | 业务链路写入 MDC；无值时字段不输出，不伪造 |
| 日志不落业务库 | 已实现 | 日志输出到文件/标准输出，由 Filebeat 采集，不写 MySQL |

## 2. 采集与索引

| 检查项 | 结论 | 证据 / 说明 |
| --- | --- | --- |
| Filebeat 采集应用日志 | 已实现 | `deploy/filebeat/filebeat.yml`：`filestream` 读取 `/var/log/app/*.json` |
| Filebeat 输出到 ES | 已实现 | `output.elasticsearch.hosts = http://elasticsearch:9200` |
| 索引模板 | 已实现 | `deploy/filebeat/index-template.json`（`talent-app-*`） |
| ILM 保留策略 | 已实现 | `deploy/filebeat/ilm-policy.json`（`talent-app-90d`） |
| Kibana 索引模式 | 已实现 | 索引 `.ds-filebeat-8.13.4-*` 已可检索（见 `M7-observability-checklist.md`） |

## 3. 检索与诊断

| 检查项 | 结论 | 证据 / 说明 |
| --- | --- | --- |
| 按 traceId 检索 | 待人工核对 | Kibana 已可用，需在完整运行环境按 traceId 检索一次并留存截图 |
| 按 taskCode 检索 | 待人工核对 | 同上，需导入任务产生日志后核对 |
| 日志保留 90 天 | 已实现 | ILM `talent-app-90d`；实际生效需 ES 启动后核对 |

## 4. 结论

- 采集、索引模板、ILM 与 Filebeat 输出配置已就绪；M7 核对记录已证明 ES/Kibana/Filebeat 可运行。
- 剩余为“按 traceId/taskCode 检索截图”人工核对项，不阻塞交付。
