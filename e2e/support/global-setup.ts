import { execFileSync } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'

/**
 * E2E 全局 setup：
 * - 未设置 E2E_ENABLED=1 时完全跳过，保证 `npm run e2e` 在未就绪环境仍“显式跳过”。
 * - 启用时 fail-fast：账号缺失、MySQL/前端/模型桩不可达直接报错，禁止把跳过当通过。
 * - 按 E2E_GROUP 应用分组清理/夹具；破坏性操作必须显式 E2E_ALLOW_DESTRUCTIVE=1。
 * - 快照标准标签字典/变更日志/建议表，供 teardown 恢复，隔离 M3-03 与 M6 污染。
 */

const ENABLED = process.env.E2E_ENABLED === '1'
const GROUP = (process.env.E2E_GROUP ?? 'default').toLowerCase()
const MYSQL = process.env.E2E_MYSQL_BIN ?? 'D:\\MySQL\\MySQL Server 8.0\\bin\\mysql.exe'
const MYSQL_USER = process.env.E2E_MYSQL_USER ?? 'root'
const MYSQL_PASSWORD = process.env.E2E_MYSQL_PASSWORD ?? '123456'
const REDIS_CONTAINER = process.env.E2E_REDIS_CONTAINER ?? 'forcast-redis'
const HEALTH_URLS = (process.env.E2E_HEALTH_URLS ?? 'http://localhost:8083/actuator/health,http://localhost:5173/')
  .split(',')
  .map((url) => url.trim())
  .filter(Boolean)

function mysql(sql: string): string {
  return execFileSync(MYSQL, ['-u', MYSQL_USER, `-p${MYSQL_PASSWORD}`, '-N'], {
    input: sql,
    encoding: 'utf8',
    stdio: ['pipe', 'pipe', 'pipe']
  })
}

function mysqlFile(file: string): void {
  const sql = fs.readFileSync(file, 'utf8')
  execFileSync(MYSQL, ['-u', MYSQL_USER, `-p${MYSQL_PASSWORD}`, '--default-character-set=utf8mb4'], {
    input: sql,
    encoding: 'utf8',
    stdio: ['pipe', 'pipe', 'pipe']
  })
}

function redisKeys(pattern: string): string[] {
  try {
    const output = execFileSync(
      'docker',
      ['exec', REDIS_CONTAINER, 'redis-cli', '--scan', '--pattern', pattern],
      { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }
    )
    return output.split(/\r?\n/).map((line) => line.trim()).filter(Boolean)
  } catch (error) {
    throw new Error(
      `Redis 清理失败：无法在容器 ${REDIS_CONTAINER} 执行 redis-cli。` +
        `请确认 Redis 已启动，或用 E2E_REDIS_CONTAINER 指定容器名。原始错误：${(error as Error).message}`
    )
  }
}

function deleteRedisKeys(pattern: string): void {
  for (const key of redisKeys(pattern)) {
    execFileSync('docker', ['exec', REDIS_CONTAINER, 'redis-cli', 'DEL', key], { stdio: 'ignore' })
  }
}

async function assertReachable(label: string, url: string): Promise<void> {
  try {
    const response = await fetch(url, { signal: AbortSignal.timeout(4000) })
    if (!response.ok) {
      throw new Error(`HTTP ${response.status}`)
    }
  } catch (error) {
    throw new Error(`E2E 依赖不可达：${label}（${url}）。原始错误：${(error as Error).message}`)
  }
}

function snapshotTagDictionary(): void {
  mysql(`
DROP TABLE IF EXISTS data_db.e2e_bak_std_skill_tag;
CREATE TABLE data_db.e2e_bak_std_skill_tag AS SELECT * FROM data_db.std_skill_tag;
DROP TABLE IF EXISTS data_db.e2e_bak_tag_change_log;
CREATE TABLE data_db.e2e_bak_tag_change_log AS SELECT * FROM data_db.tag_change_log;
DROP TABLE IF EXISTS data_db.e2e_bak_adjustment_suggestion;
CREATE TABLE data_db.e2e_bak_adjustment_suggestion AS SELECT * FROM data_db.adjustment_suggestion;
`)
}

/**
 * 快照模型路由字段：M7 会临时保存主备策略，teardown 按快照恢复，避免污染运行时路由。
 */
function snapshotModelRoute(): void {
  mysql(`
DROP TABLE IF EXISTS ai_db.e2e_bak_model_route;
CREATE TABLE ai_db.e2e_bak_model_route AS
SELECT id AS model_id, route_role, route_trigger_json, route_enabled FROM ai_db.model_config;
`)
}

function requireDestructive(operation: string): void {
  if (process.env.E2E_ALLOW_DESTRUCTIVE !== '1') {
    throw new Error(
      `分组 ${GROUP} 需要执行破坏性夹具（${operation}），但未设置 E2E_ALLOW_DESTRUCTIVE=1。` +
        '请通过 scripts/e2e-gate.ps1 运行（会先备份数据库），不要直接在共享库上执行。'
    )
  }
}

function sqlFile(name: string): string {
  return path.join(__dirname, 'sql', name)
}

export default async function globalSetup(): Promise<void> {
  if (!ENABLED) {
    return
  }
  if (!process.env.E2E_ACCOUNT || !process.env.E2E_PASSWORD) {
    throw new Error('E2E_ENABLED=1 时必须设置 E2E_ACCOUNT / E2E_PASSWORD（禁止把跳过当通过）')
  }
  // MySQL 可用性：失败即环境阻塞，不静默继续。
  mysql('SELECT 1;')

  if (process.env.E2E_SKIP_HEALTHCHECK !== '1') {
    for (const url of HEALTH_URLS) {
      await assertReachable('运行环境', url)
    }
    if (process.env.E2E_USE_MODEL_STUB !== '0') {
      await assertReachable('模型桩 9999', 'http://127.0.0.1:9999')
    }
  }

  snapshotTagDictionary()

  switch (GROUP) {
    case 'm2-01':
    case 'm2-02':
    case 'm2-03':
    case 'm2-04':
    case 'm2-05':
    case 'm2-06':
    case 'm2-07':
    case 'm2-parse':
    case 'm2-ac99':
      requireDestructive('清空导入批次数据')
      mysqlFile(sqlFile('clean-import.sql'))
      deleteRedisKeys('mq:idempotent:ai-tagging-*')
      break
    case 'm3-01':
      requireDestructive('清空导入批次数据')
      mysqlFile(sqlFile('clean-import.sql'))
      deleteRedisKeys('mq:idempotent:ai-tagging-*')
      break
    case 'm3-02..06':
      deleteRedisKeys('mq:idempotent:ai-tagging-*')
      break
    case 'm5':
      requireDestructive('重建岗位与课程库最小夹具')
      mysqlFile(sqlFile('m5-minimal-fixture.sql'))
      break
    case 'm6':
      requireDestructive('植入 2026Q3 江苏岗位夹具')
      mysqlFile(sqlFile('m6-q3-fixture.sql'))
      mysql('DELETE FROM data_db.adjustment_suggestion;')
      deleteRedisKeys('mq:idempotent:suggestion-*')
      break
    case 'm7':
      requireDestructive('清理 E2E 报告/模型/采集残留并植入历史报告夹具')
      mysqlFile(sqlFile('m7-fixtures.sql'))
      snapshotModelRoute()
      break
    default:
      break
  }
}
