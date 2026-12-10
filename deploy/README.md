# 部署编排说明（deploy/docker-compose.yml）

> 依据：`plan.md` §4.2.1 部署与网络架构、§4.4 中间件使用清单。
> 形态：本机 Docker 单机集中式；主备为后续运维可选项，不纳入本期编排。

## 1. 前置条件

| 依赖 | 要求 | 说明 |
| --- | --- | --- |
| Docker | Docker Engine / Docker Desktop + Compose v2 | 校验命令：`docker compose version` |
| MySQL | 本机实例 8.0.x（已验证 8.0.43） | 本编排不启动 MySQL；容器经 `host.docker.internal:3306` 访问 |
| 业务库 | `user_db`、`ai_db`、`data_db`、`curriculum_db` | 按 `deploy/mysql/schema-dev.sql` 及增量脚本初始化 |
| 调度库 | `xxl_job` | 执行 `deploy/xxl-job/tables_xxl_job.sql` |
| 后端/前端 | 网关 8080、user 8081、ai 8082、data 8083、curriculum 8084；前端 5173（开发） | 可用根目录 `start-dev.ps1` 启动 |

## 2. 一键启动与停止

```powershell
# 复制环境变量模板（Compose 会自动读取 deploy/.env）
Copy-Item deploy/.env.example deploy/.env
# 必须填写 MYSQL_PASSWORD、XXL_JOB_ACCESS_TOKEN、GRAFANA_ADMIN_PASSWORD 等必填项，
# 未填写时 Compose 会直接报错退出（fail-fast，避免以弱默认凭据启动）

# 启动全部中间件与入口（Nginx）
docker compose -f deploy/docker-compose.yml up -d

# 查看状态（含健康检查）
docker compose -f deploy/docker-compose.yml ps

# 停止（保留数据卷）
docker compose -f deploy/docker-compose.yml down

# 停止并删除数据卷（会清空 Redis/Nacos/ES/Prometheus/Grafana 数据）
docker compose -f deploy/docker-compose.yml down -v
```

只启动部分组件时按服务名指定，例如：

```powershell
docker compose -f deploy/docker-compose.yml up -d redis rocketmq-namesrv rocketmq-broker nacos
```

## 3. 容器、端口与资源配额

除 Nginx 外，所有端口均绑定 `127.0.0.1`，仅本机可达；对外只开放 Nginx 的 80/443。

| 服务 | 容器名 | 端口（宿主绑定） | CPU 上限 | 内存上限 | 说明 |
| --- | --- | --- | --- | --- | --- |
| nginx | forcast-nginx | `0.0.0.0:80`、`0.0.0.0:443` | 0.25 | 128M | 唯一对外入口；静态页 + `/api` 反代 |
| redis | forcast-redis | `127.0.0.1:6379` | 0.50 | 256M | 缓存、限流、幂等键；AOF 持久化 |
| rocketmq-namesrv | forcast-rocketmq-namesrv | `127.0.0.1:9876` | 0.50 | 512M | 注册中心 |
| rocketmq-broker | forcast-rocketmq-broker | `127.0.0.1:20911` | 1.00 | 1G | 30911 位于 Windows 保留段，改用 20911 |
| nacos | forcast-nacos | `127.0.0.1:8848/9848/9849` | 1.00 | 1G | standalone，鉴权关闭（内网） |
| elasticsearch | forcast-elasticsearch | `127.0.0.1:9200` | 1.50 | 2G | 单节点，堆 1G；全局检索只读索引 |
| kibana | forcast-kibana | `127.0.0.1:5601` | 1.00 | 1G | 日志检索与看板 |
| filebeat | forcast-filebeat | 无 | 0.25 | 256M | 采集仓库 `logs/*.json` 到 ES |
| prometheus | forcast-prometheus | `127.0.0.1:9090` | 0.50 | 512M | 抓取宿主机 8080-8084 Actuator |
| grafana | forcast-grafana | `127.0.0.1:${GRAFANA_PORT:-3000}` | 0.50 | 512M | 预置 Prometheus 数据源与概览看板 |
| xxl-job-admin | forcast-xxl-job-admin | `127.0.0.1:${XXL_JOB_ADMIN_PORT:-8090}` | 0.50 | 512M | 连接本机 MySQL `xxl_job` |

合计资源上限约 7.5 CPU / 8.75G 内存，按单机集中式预留。

## 4. 启动后验证

```powershell
# Nginx 入口
curl.exe -I http://localhost/

# 中间件健康
curl.exe http://localhost:9200/_cluster/health
curl.exe http://localhost:5601/api/status
curl.exe http://localhost:9090/-/healthy
curl.exe http://localhost:8848/nacos/
```

预期：ES 单节点为 `yellow`；Kibana `status.overall.level=available`；Prometheus `Prometheus Server is Healthy.`。
Prometheus 的 5 个抓取目标（8080-8084）需先启动后端服务，否则显示 `down`。

## 5. 环境变量

`deploy/.env.example` 提供可覆盖项，复制为 `deploy/.env` 后生效：

| 变量 | 默认值 | 用途 |
| --- | --- | --- |
| `NGINX_HTTP_PORT` / `NGINX_HTTPS_PORT` | 80 / 443 | 本机 80 被占用时可改 8088 / 8443 |
| `GRAFANA_PORT` | 3000 | Windows 保留端口冲突时改 13000 |
| `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` | admin / **必填** | Grafana 管理账号；口令不得使用 admin 等弱口令 |
| `XXL_JOB_ADMIN_PORT` | 8090 | 调度中心访问端口 |
| `MYSQL_USERNAME` / `MYSQL_PASSWORD` | root / **必填** | XXL-Job 连接本机 MySQL 使用；禁止使用 123456 等弱口令 |
| `XXL_JOB_ACCESS_TOKEN` | **必填** | 执行器注册令牌；需与管理端一致，禁止使用 default_token |

`.env` 中的其他地址项供后端启动脚本使用，不参与 Compose 变量替换。

后端各服务的数据库口令分别通过 `USER_DB_PASSWORD`、`AI_DB_PASSWORD`、`DATA_DB_PASSWORD`、`CURRICULUM_DB_PASSWORD` 注入（`start-dev.ps1` 会统一设置），未提供时服务启动失败。

## 6. 生产注意事项

- 后端启动前必须提供 `JWT_SECRET`（网关与 user-service 一致，≥32 字节）与 `MODEL_KEY_SECRET`（ai-service 用于派生模型 Key 加密密钥）；未配置时服务启动失败，禁止回落开发默认值。
- `deploy/.env` 含真实口令，禁止提交到 Git；仓库仅保留 `.env.example` 模板。
- `deploy/mysql/seed-super-admin.sql` 仅用于本地开发库（含开发口令），禁止在生产库执行；生产管理员账号须另行创建并立即改密。
- `deploy/xxl-job/tables_xxl_job.sql` 初始化出的 `admin` 账号使用上游默认口令，部署后必须立即修改密码。
- `logs/` 下的 E2E 报告与 trace 可能包含测试账号口令与请求体，对外拷贝前须清理。
- `deploy/nginx/certs/` 为开发自签证书，生产必须替换为正式证书。
- `deploy/nginx/nginx.conf` 当前将 `/` 反代到前端开发服务 `host.docker.internal:5173`；生产应改为静态目录或前端构建产物托管。
- 管理面端口仅绑定 `127.0.0.1`，校园网不可直接访问；如需远程运维，通过堡垒机/SSH 隧道，不得改为 `0.0.0.0`。
- 数据备份见 `deploy/backup/mysql-backup.ps1` 与 `deploy/backup/restore-drill.ps1`（每日全量、保留 7 天）。
- AI 模型接入不随编排种子化，需在系统管理 → AI 大模型配置中启用真实模型后使用。
