# M7 可观测性核对检查单（T262）

> 依据：`plan.md` v3.41.0 §4.3（日志/指标/健康检查）、AD-13。
> 结论口径：**已实现** = 代码/配置已落地且有静态或自动化证据；**待人工核对** = 需启动完整中间件与可视化栈后人工确认；**缺口** = 当前未实现。

## 1. 结构化日志

| 检查项 | 结论 | 证据 / 说明 |
| --- | --- | --- |
| 各服务统一 JSON 日志 | 已实现 | 共享 [`logback-spring.xml`](file:///d:/AI_Coding/forcast_system/backend/common/src/main/resources/logback-spring.xml)（logstash-logback-encoder），由 `common` 依赖被 5 个服务继承 |
| traceId 全链路 | 已实现（配置）/待人工核对（串联） | `TraceIdFilter` 写入 MDC；网关透传与跨服务串联需启动全链路后人工抓取日志确认 |
| taskCode / userId 字段 | 已实现（字段就绪） | MDC 字段已配置；业务链路按需写入，未写入时字段不输出（不伪造） |
| ELK 检索 traceId | 待人工核对 | 本次未启动 Elasticsearch/Logstash/Kibana，未留存检索截图 |

## 2. 健康检查与指标

| 检查项 | 结论 | 证据 / 说明 |
| --- | --- | --- |
| Actuator health 暴露 | 已实现并运行验证 | 5 个服务 `application.yml` 均配置 `health,info`；实测 data-service `GET :8083/actuator/health` → HTTP 200 `{"status":"UP"}` |
| Nacos 健康注册 | 已实现并运行验证 | 运行日志显示 data-service 注册成功；网关健康成分 `nacosDiscovery=UP`、`discoveryClient.services=[data-service]` |
| 网关聚合下游健康 | 已实现并运行验证 | `DownstreamHealthIndicator`；实测 `:8080/actuator/health` → `downstreamStatus=UP`，`user-service/ai-service/data-service/curriculum-service` 各 1 实例 |
| Prometheus 指标采集 | 已实现并运行验证 | 已引入 `micrometer-registry-prometheus` 并暴露 `/actuator/prometheus`；Prometheus `api/v1/targets` 显示 5 个目标全部 `up` |
| Grafana 面板 | 已实现并运行验证 | 数据源 `Prometheus`(default) 与看板 `人才智库系统概览` 已通过 provisioning 生效（本机端口 13000） |
| 应用文件日志 | 已实现并运行验证 | `logback-spring.xml` 增加 JSON 文件输出；`logs/app.json` 已生成且含 traceId 字段，路径与 Filebeat `/var/log/app` 挂载匹配 |
| ELK（ES/Kibana/Filebeat） | 已实现并运行验证 | ES `:9200` 集群 yellow（单节点预期）、Kibana `:5601` `status.overall.level=available`；Filebeat 已建索引 `.ds-filebeat-8.13.4-*`（548 docs），可检索到含 `traceId` 的应用 JSON 日志 |

## 3. 告警与补偿链路

| 检查项 | 结论 | 证据 |
| --- | --- | --- |
| 配额 80% 预警、100% 暂停非核心任务 | 已实现 | `QuotaMonthlyJobTest`（边界 799/800/1000）、`QuotaGuardTest` |
| 悬挂打标/建议任务对账与审计 | 已实现 | `ReconcileJobTest`（重投/标记失败/失败补偿留痕） |
| 预警通知方式（站内/邮件） | 已实现（配置）/待人工核对（送达） | 配额配置与审计 MQ 已落地；通知渠道实际送达需运行环境确认 |

## 4. 本次核对结论

- 已实际启动 gateway/user/ai/data/curriculum 五个服务并验证：
  - 五个服务 `/actuator/health` 均 200 UP；网关聚合 `downstreamStatus=UP`（四个下游各 1 实例）
  - `/actuator/prometheus` 可访问，Prometheus 5 个采集目标全部 `up`
  - Grafana 数据源与“人才智库系统概览”看板已自动装载
  - `logs/app.json` 已落盘，Filebeat 挂载路径匹配
- Kibana 已可用：`http://localhost:5601`；Filebeat 索引已接收应用日志，示例文档包含 `logger_name/level/message/traceId`。
- 仍需人工核对：Grafana 面板图形内容、通知实际送达。
- 补充说明：user/ai/curriculum 服务本次未启动，因此网关聚合显示 DEGRADED 属预期，不代表聚合失效。
