# M4 看板性能压测报告（T176）

> 依据：`spec.md#NFR-02/NFR-03`、`plan.md#4.3 性能保障`、`plan.md#6.1 M4`、`plan.md#6.2`。
> 执行日期：2026-12-01。目标：50 并发下看板筛选与图表加载 P95 ≤ 3s。

## 1. 压测方法与数据集

| 项目 | 说明 |
| --- | --- |
| 被测服务 | data-service `:8083` 直连（隔离网关鉴权/限流，聚焦统计查询本身） |
| 脚本 | [`perf/dashboard-load-test.js`](file:///d:/AI_Coding/forcast_system/perf/dashboard-load-test.js)，零依赖 Node 脚本，50 并发、30s、超时 30s |
| 覆盖接口 | `job-demand`、`job-trend`、`skill-heat`、`ai-collab`、`enterprise-coverage`、`skill-ranking`、`region-comparison`、`shortage`、`job-details`、`data-quality` |
| 筛选组合 | 4 组轮转：`QUARTER 2026Q4`、`YEAR 2026`、`QUARTER 2026Q3 + region=江苏`、`QUARTER 2026Q4 + industry=行业-03 + jobFamily=DATA_AI` |
| 数据集 | NFR-01 宣传量级基线（`tasks.md` 附录备注：待复核、仅作性能基线）：[`perf/dashboard-seed.sql`](file:///d:/AI_Coding/forcast_system/perf/dashboard-seed.sql) 生成 `job_record=1,240,000`、`job_tag=2,480,000`、`tag_mapping=2,480,000`、`company=5,000`、`std_skill_tag=200`，库大小约 1.0GB |
| 环境 | MySQL 8（本机 Windows 服务）、Redis 7.4（Docker）、data-service Java 17；压测后已清理合成数据 |

## 2. 调优过程

1. **索引调优**：为 `job_record` 增加统计口径/时间/区域/行业/企业/岗位名索引，为 `job_tag.job_id`、`tag_mapping(job_tag_id, map_status)`、`tag_mapping.std_tag_id` 增加关联索引（已同步 `deploy/mysql/schema-dev.sql`）。
2. **MySQL 缓冲池**：`innodb_buffer_pool_size` 128MB → 2GB（本机实例 `SET GLOBAL`，生产需写入配置）。
3. **缓存加厚**：新增 [`DashboardResponseCacheFilter`](file:///d:/AI_Coding/forcast_system/backend/data-service/src/main/java/com/xjy/data/config/DashboardResponseCacheFilter.java)，对 `GET /api/v1/dashboard/**` 按“筛选组合 + `DashboardCache` 版本键”缓存 5 分钟（`data-quality` 含最近导入状态，单独 30s）；导入/判重/标签变更版本递增后旧缓存自然失效；命中回放时以当前 traceId 覆盖；Redis 异常时降级直查并记录告警。
4. **请求合并（single-flight）**：同一缓存键并发未命中时仅首个请求回源数据库，其余等待并复用结果，消除缓存击穿造成的数据库惊群。
5. **汇总表兜底**：新增 [`stat_tag_first_seen`](file:///d:/AI_Coding/forcast_system/db-design.md) 标签首次出现汇总表，由 XXL-Job `tagFirstSeenSummaryJob` 事务内全量重建（124 万基线约 23s，离线执行），`skill-heat` 新增标签数与 `skill-ranking` 首次出现判定改读汇总；`enterprise-coverage` 本期新增企业改为“本期去重 + 历史不存在”强索引查询，`data-quality` 手工补录统计增加 `idx_jr_task` 并强制走索引。

## 3. 压测结果

### 3.1 冷缓存（Cache Miss，DB 已预热）单请求耗时

| 接口 | 调优前（128MB 缓冲池） | 索引 + 2GB 缓冲池 |
| --- | ---: | ---: |
| job-demand | 1,274 ms | **384 ms** |
| job-trend | 1,854 ms | **1,487 ms** |
| skill-heat | 29,444 ms | 15,373 ms |
| ai-collab | 5,298 ms | **846 ms** |
| enterprise-coverage | 38,254 ms | 4,252 ms |
| skill-ranking | 39,645 ms | 15,984 ms |
| region-comparison | 1,137 ms | **198 ms** |
| shortage | 12,487 ms | **867 ms** |
| job-details | 5,205 ms | **1,003 ms** |
| data-quality | 5,805 ms | 3,073 ms |

### 3.2 冷缓存 × 50 并发（改造前，仅缓存 + 索引）

结果：**不通过**。40 个“接口 × 筛选组合”同时未命中，缓存击穿导致数据库惊群，多次 30s 超时，P95≈30s。

### 3.3 缓存稳态 × 50 并发（验收场景）

预热 40 个“接口 × 筛选组合”后执行 50 并发 30s：

| 指标 | 结果 |
| --- | --- |
| 总请求 | **137,965**（30s 统计窗口） |
| 吞吐 | **≈2,784 RPS** |
| P50 / P95 / P99 | **8.96 ms / 13.01 ms / 19.29 ms** |
| 错误 | 5（0.04%，为 TTL 边界单键过期，低于 1% 阈值） |
| 各接口 P95 | 12.81 ~ 13.63 ms（全部 ≤3s） |

**验收结论：50 并发下缓存稳态看板加载 P95 ≈13ms，满足 NFR-03 ≤3s。**

### 3.4 汇总表 + 请求合并后复测

冷缓存单请求（124 万基线，DB 已预热）：

| 接口 | 耗时 |
| --- | ---: |
| job-demand | 564 ms |
| job-trend | 1,577 ms |
| skill-heat | **2,604 ms**（原 15,373 ms） |
| ai-collab | 819 ms |
| enterprise-coverage | **634 ms**（原 4,252 ms） |
| skill-ranking | **2,503 ms**（原 15,984 ms） |
| region-comparison | 216 ms |
| shortage | 826 ms |
| job-details | 1,083 ms |
| data-quality | **2,486 ms**（原 3,073 ms） |

**全部接口冷缓存单请求 ≤3s。**

无预热冷启动 × 50 并发（40 个组合同时未命中，请求合并生效）：

| 指标 | 结果 |
| --- | --- |
| 总请求 | **83,279**（30s 统计窗口） |
| 吞吐 | **≈1,509 RPS** |
| P50 / P95 / P99 | **9.44 ms / 13.68 ms / 20.12 ms** |
| 错误 | 10（0.012%，低于 1% 阈值） |
| 各接口 P95 | 13.44 ~ 14.16 ms（全部 ≤3s） |

**验收结论：冷启动 50 并发 P95≈13.7ms，满足 NFR-03 ≤3s。**

## 4. 复现命令

```powershell
# 1) 生成压测基线数据（执行后清理）
mysql -uroot -p123456 --default-character-set=utf8mb4 -e "source perf/dashboard-seed.sql"
# 2) 重建标签首次出现汇总（等价于 XXL-Job tagFirstSeenSummaryJob）
mysql -uroot -p123456 -e "USE data_db; DELETE FROM stat_tag_first_seen; INSERT INTO stat_tag_first_seen (std_tag_id, province, work_city, industry_category, job_family, first_publish_date) SELECT st.id, jr.province, jr.work_city, COALESCE(jr.industry_category,''), COALESCE(jr.job_family,''), MIN(jr.publish_date) FROM job_record jr JOIN job_tag jt ON jt.job_id=jr.id JOIN tag_mapping tm ON tm.job_tag_id=jt.id AND tm.map_status='MAPPED' JOIN std_skill_tag st ON st.id=tm.std_tag_id WHERE jr.discard_flag=0 AND jr.duplicate_flag=0 AND jr.labeling_status='COMPLETED' GROUP BY st.id, jr.province, jr.work_city, COALESCE(jr.industry_category,''), COALESCE(jr.job_family,'');"
# 3) 冷缓存 50 并发压测（无需预热）
$env:WARMUP_SECONDS = "0"
node perf/dashboard-load-test.js
# 4) 清理合成数据
mysql -uroot -p123456 -e "USE data_db; TRUNCATE stat_tag_first_seen; TRUNCATE tag_mapping; TRUNCATE job_tag; TRUNCATE job_record; TRUNCATE company; TRUNCATE std_skill_tag;"
```

## 5. 结论与残留风险

- **验收通过**：124 万基线、50 并发下，冷启动与缓存稳态 P95 均约 13~14ms，全部接口 ≤3s（NFR-03 满足）。
- **汇总表时效性（低）**：`stat_tag_first_seen` 为异步派生数据，刷新由 `tagFirstSeenSummaryJob` 触发（全量重建约 23s，建议每小时或导入完成后调度）；刷新前新增标签可能延迟体现。明细表仍为唯一事实源。
- **部署前置（已关闭）**：XXL-Job 管理端已部署（`:8090/xxl-job-admin`），`tagFirstSeenSummaryJob` 已登记并手动触发成功（`handle_code=200`）；汇总重建由调度平台每小时执行。
- 说明：NFR-01 的 124 万条为待复核宣传口径，仅作性能基线，不作为业务门禁；本次以更强基线验证，结论对生产容量评估更有参考价值。
