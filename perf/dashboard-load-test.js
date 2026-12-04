#!/usr/bin/env node
/**
 * T176 看板 50 并发压测脚本（零依赖，Node 18+）。
 *
 * 覆盖：岗位需求总量、趋势、技能热度、AI 协同、企业覆盖、技能排行、区域对比、
 *       紧缺双向、岗位明细、数据覆盖与质量，共 10 个看板接口 × 4 组筛选条件轮转。
 *
 * 用法：
 *   node perf/dashboard-load-test.js
 *   BASE_URL=http://localhost:8080/api/v1 CONCURRENCY=50 DURATION_SECONDS=30 node perf/dashboard-load-test.js
 *
 * 说明：
 * - 默认直连 data-service（8083），隔离网关鉴权与限流对 NFR-03 的影响；
 * - WARMUP_SECONDS 内请求不计入统计（warmup 计为预热）；
 * - 任一接口 P95 > 3s 或错误率 > 1% 时退出码为 1（验收不通过）；
 * - 表格输出每接口 P50/P95/P99、错误数与 RPS，并输出整体汇总 JSON。
 */

const http = require('node:http')

const BASE_URL = process.env.BASE_URL || 'http://localhost:8083/api/v1'
const CONCURRENCY = Number(process.env.CONCURRENCY || 50)
const DURATION_SECONDS = Number(process.env.DURATION_SECONDS || 30)
const WARMUP_SECONDS = Number(process.env.WARMUP_SECONDS || 5)
const TIMEOUT_MS = Number(process.env.TIMEOUT_MS || 30000)
const P95_LIMIT_MS = Number(process.env.P95_LIMIT_MS || 3000)

const FILTERS = [
  'periodType=QUARTER&periodValue=2026Q4',
  'periodType=YEAR&periodValue=2026',
  'periodType=QUARTER&periodValue=2026Q3&region=%E6%B1%9F%E8%8B%8F',
  'periodType=QUARTER&periodValue=2026Q4&industry=%E8%A1%8C%E4%B8%9A-03&jobFamily=DATA_AI'
]

const ENDPOINTS = [
  ['job-demand', '/dashboard/job-demand', ''],
  ['job-trend', '/dashboard/job-trend', 'view=MONTH'],
  ['skill-heat', '/dashboard/skill-heat', ''],
  ['ai-collab', '/dashboard/ai-collab', ''],
  ['enterprise-coverage', '/dashboard/enterprise-coverage', ''],
  ['skill-ranking', '/dashboard/skill-ranking', 'topN=10'],
  ['region-comparison', '/dashboard/region-comparison', 'city=%E4%B8%8A%E6%B5%B7'],
  ['shortage', '/dashboard/shortage', ''],
  ['job-details', '/dashboard/job-details', 'page=1&size=20'],
  ['data-quality', '/dashboard/data-quality', '']
]

const tasks = []
for (const [name, path, extra] of ENDPOINTS) {
  for (const filter of FILTERS) {
    const suffix = extra ? `&${extra}` : ''
    tasks.push({ name, url: `${BASE_URL}${path}?${filter}${suffix}` })
  }
}

function percentile(sorted, p) {
  if (sorted.length === 0) return null
  const index = Math.min(sorted.length - 1, Math.ceil((p / 100) * sorted.length) - 1)
  return sorted[index]
}

function summarize(name, latencies, errors) {
  const sorted = [...latencies].sort((a, b) => a - b)
  return {
    endpoint: name,
    count: sorted.length,
    errors,
    p50: percentile(sorted, 50),
    p95: percentile(sorted, 95),
    p99: percentile(sorted, 99),
    max: sorted.length ? sorted[sorted.length - 1] : null,
    mean: sorted.length ? Math.round(sorted.reduce((a, b) => a + b, 0) / sorted.length) : null
  }
}

function requestOnce(url) {
  return new Promise((resolve) => {
    const started = process.hrtime.bigint()
    const req = http.get(url, { timeout: TIMEOUT_MS }, (res) => {
      res.resume()
      res.on('end', () => {
        const ms = Number(process.hrtime.bigint() - started) / 1e6
        resolve({ ok: res.statusCode >= 200 && res.statusCode < 400, ms })
      })
    })
    req.on('timeout', () => {
      req.destroy(new Error('timeout'))
    })
    req.on('error', () => {
      const ms = Number(process.hrtime.bigint() - started) / 1e6
      resolve({ ok: false, ms })
    })
  })
}

async function worker(id, deadline, warmupDeadline, stats) {
  let cursor = id
  while (Date.now() < deadline) {
    const task = tasks[cursor % tasks.length]
    cursor += CONCURRENCY
    const result = await requestOnce(task.url)
    const inWarmup = Date.now() < warmupDeadline
    if (!inWarmup) {
      const bucket = stats.get(task.name)
      bucket.latencies.push(result.ms)
      if (!result.ok) bucket.errors += 1
    }
  }
}

async function main() {
  const stats = new Map(ENDPOINTS.map(([name]) => [name, { latencies: [], errors: 0 }]))
  const startedAt = Date.now()
  const warmupDeadline = startedAt + WARMUP_SECONDS * 1000
  const deadline = warmupDeadline + DURATION_SECONDS * 1000

  console.log(`T176 看板压测：base=${BASE_URL} concurrency=${CONCURRENCY} ` +
    `warmup=${WARMUP_SECONDS}s duration=${DURATION_SECONDS}s tasks=${tasks.length}`)

  await Promise.all(
    Array.from({ length: CONCURRENCY }, (_, i) => worker(i, deadline, warmupDeadline, stats))
  )

  const elapsedSeconds = (Date.now() - startedAt) / 1000
  const rows = [...stats.entries()].map(([name, value]) => summarize(name, value.latencies, value.errors))
  const totalCount = rows.reduce((sum, row) => sum + row.count, 0)
  const totalErrors = rows.reduce((sum, row) => sum + row.errors, 0)
  const overallLatencies = [...stats.values()].flatMap((value) => value.latencies)
  const overall = summarize('ALL', overallLatencies, totalErrors)

  console.table(rows.map((row) => ({
    接口: row.endpoint,
    请求数: row.count,
    错误: row.errors,
    P50ms: row.p50,
    P95ms: row.p95,
    P99ms: row.p99,
    最大ms: row.max,
    均值ms: row.mean
  })))

  console.log(JSON.stringify({
    baseUrl: BASE_URL,
    concurrency: CONCURRENCY,
    durationSeconds: elapsedSeconds,
    totalRequests: totalCount,
    totalErrors,
    rps: Math.round((totalCount / elapsedSeconds) * 10) / 10,
    overall,
    endpoints: rows
  }, null, 2))

  const failed = rows.filter((row) => row.p95 === null || row.p95 > P95_LIMIT_MS ||
    row.errors / Math.max(1, row.count) > 0.01)
  if (failed.length > 0) {
    console.error(`验收不通过：${failed.map((row) => `${row.endpoint}(P95=${row.p95}ms,errors=${row.errors})`).join(', ')}`)
    process.exit(1)
  }
  console.log(`验收通过：全部接口 P95 ≤ ${P95_LIMIT_MS}ms，错误率 ≤ 1%`)
}

main().catch((error) => {
  console.error(error)
  process.exit(2)
})
