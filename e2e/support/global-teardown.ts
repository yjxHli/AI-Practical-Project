import { execFileSync } from 'node:child_process'
import fs from 'node:fs'

/**
 * E2E 全局 teardown：
 * - 清理 source_channel='E2E-M6' 的夹具岗位与标签。
 * - M7（E2E_GROUP=m7）清理 E2E 报告/模型/采集/课程附件残留，并按快照恢复模型路由字段。
 * - 从 e2e_bak_* 快照恢复 std_skill_tag / tag_change_log / adjustment_suggestion，
 *   避免 M3-03 合并与 M6 建议污染共享字典；恢复后校验计数一致。
 * - 不删除任何历史日志；数据库全量恢复由 scripts/e2e-gate.ps1 负责。
 */

const ENABLED = process.env.E2E_ENABLED === '1'
const GROUP = (process.env.E2E_GROUP ?? 'default').toLowerCase()
const MYSQL = process.env.E2E_MYSQL_BIN ?? 'D:\\MySQL\\MySQL Server 8.0\\bin\\mysql.exe'
const MYSQL_USER = process.env.E2E_MYSQL_USER ?? 'root'
const MYSQL_PASSWORD = process.env.E2E_MYSQL_PASSWORD ?? '123456'

function mysql(sql: string): string {
  return execFileSync(MYSQL, ['-u', MYSQL_USER, `-p${MYSQL_PASSWORD}`, '-N'], {
    input: sql,
    encoding: 'utf8',
    stdio: ['pipe', 'pipe', 'pipe']
  })
}

/** 原样输出（不转义反斜杠），用于读取本地文件绝对路径。 */
function mysqlRaw(sql: string): string {
  return execFileSync(MYSQL, ['-u', MYSQL_USER, `-p${MYSQL_PASSWORD}`, '-N', '-r'], {
    input: sql,
    encoding: 'utf8',
    stdio: ['pipe', 'pipe', 'pipe']
  })
}

function tableExists(schema: string, name: string): boolean {
  const output = mysql(
    `SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA='${schema}' AND TABLE_NAME='${name}';`
  )
  return Number(output.trim()) > 0
}

/** M7 隔离清理：删除 UUID 命名的临时附件文件，再按 E2E 前缀删库表残留。 */
function cleanupM7(): void {
  if (tableExists('curriculum_db', 'course_attachment')) {
    const paths = mysqlRaw(`
SELECT stored_path FROM curriculum_db.course_attachment WHERE original_name LIKE 'E2E-%';`)
      .split(/\r?\n/)
      .map((line) => line.trim())
      .filter(Boolean)
    for (const filePath of paths) {
      try {
        fs.unlinkSync(filePath)
      } catch {
        // 文件已不存在时忽略：清理目标是“无残留”，不因重复删除失败。
      }
    }
  }

  mysql(`
USE data_db;
DELETE rs FROM data_db.report_suggestion rs
  JOIN data_db.report r ON r.id = rs.report_id
 WHERE r.report_name LIKE 'E2E-%';
DELETE FROM data_db.report WHERE report_name LIKE 'E2E-%';
DELETE FROM data_db.import_task WHERE source_channel = 'E2E-M7';
DELETE FROM data_db.collect_task
 WHERE source_channel = 'E2E-M7' OR task_name LIKE 'E2E-M7-%';
DELETE FROM curriculum_db.course_attachment WHERE original_name LIKE 'E2E-%';
DELETE mq FROM ai_db.model_quota mq
  JOIN ai_db.model_config mc ON mc.id = mq.model_id
 WHERE mc.model_name LIKE 'E2E-%';
DELETE FROM ai_db.model_config WHERE model_name LIKE 'E2E-%';
DELETE FROM user_db.sys_account WHERE account_name LIKE 'e2e\_m7\_%';
`)

  if (tableExists('ai_db', 'e2e_bak_model_route')) {
    mysql(`
UPDATE ai_db.model_config mc
  JOIN ai_db.e2e_bak_model_route bak ON bak.model_id = mc.id
   SET mc.route_role = bak.route_role,
       mc.route_trigger_json = bak.route_trigger_json,
       mc.route_enabled = bak.route_enabled;
DROP TABLE IF EXISTS ai_db.e2e_bak_model_route;
`)
  }
}

export default async function globalTeardown(): Promise<void> {
  if (!ENABLED) {
    return
  }

  // 1) 清理 M6 夹具
  mysql(`
USE data_db;
SET FOREIGN_KEY_CHECKS = 0;
DELETE tm FROM data_db.tag_mapping tm
  JOIN data_db.job_tag jt ON jt.id = tm.job_tag_id
  JOIN data_db.job_record jr ON jr.id = jt.job_id
 WHERE jr.source_channel = 'E2E-M6';
DELETE jt FROM data_db.job_tag jt
  JOIN data_db.job_record jr ON jr.id = jt.job_id
 WHERE jr.source_channel = 'E2E-M6';
DELETE FROM data_db.job_record WHERE source_channel = 'E2E-M6';
SET FOREIGN_KEY_CHECKS = 1;
`)

  // 2) 恢复快照（仅当 setup 已创建快照）
  const hasSnapshot =
    tableExists('data_db', 'e2e_bak_std_skill_tag') &&
    tableExists('data_db', 'e2e_bak_tag_change_log') &&
    tableExists('data_db', 'e2e_bak_adjustment_suggestion')
  if (!hasSnapshot) {
    throw new Error('E2E 标签快照缺失，无法确认隔离是否成功；请检查 global-setup 是否执行完成')
  }

  mysql(`
SET FOREIGN_KEY_CHECKS = 0;
DELETE FROM data_db.std_skill_tag;
INSERT INTO data_db.std_skill_tag SELECT * FROM data_db.e2e_bak_std_skill_tag;
DELETE FROM data_db.tag_change_log;
INSERT INTO data_db.tag_change_log SELECT * FROM data_db.e2e_bak_tag_change_log;
DELETE FROM data_db.adjustment_suggestion;
INSERT INTO data_db.adjustment_suggestion SELECT * FROM data_db.e2e_bak_adjustment_suggestion;
SET FOREIGN_KEY_CHECKS = 1;
`)

  // 3) M7 定向清理与模型路由恢复
  if (GROUP.startsWith('m7')) {
    cleanupM7()
  }

  // 4) 校验：快照计数一致且无残留夹具岗位
  const verify = mysql(`
SELECT
  (SELECT COUNT(*) FROM data_db.std_skill_tag) - (SELECT COUNT(*) FROM data_db.e2e_bak_std_skill_tag),
  (SELECT COUNT(*) FROM data_db.tag_change_log) - (SELECT COUNT(*) FROM data_db.e2e_bak_tag_change_log),
  (SELECT COUNT(*) FROM data_db.adjustment_suggestion) - (SELECT COUNT(*) FROM data_db.e2e_bak_adjustment_suggestion),
  (SELECT COUNT(*) FROM data_db.job_record WHERE source_channel = 'E2E-M6');
`)
  const [tagDiff, logDiff, suggestionDiff, leftoverJobs] = verify.trim().split(/\s+/).map(Number)
  if (tagDiff !== 0 || logDiff !== 0 || suggestionDiff !== 0 || leftoverJobs !== 0) {
    throw new Error(
      `E2E teardown 校验失败：标签差 ${tagDiff}、变更日志差 ${logDiff}、建议差 ${suggestionDiff}、残留夹具岗位 ${leftoverJobs}`
    )
  }

  // 5) 删除快照表
  mysql(`
DROP TABLE IF EXISTS data_db.e2e_bak_std_skill_tag;
DROP TABLE IF EXISTS data_db.e2e_bak_tag_change_log;
DROP TABLE IF EXISTS data_db.e2e_bak_adjustment_suggestion;
`)
}
