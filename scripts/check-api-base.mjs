/**
 * 启动脚本：校验前端 API 基座与网关/Nginx 前缀一致。
 * Implements: plan.md#3.3 环境与配置（.env 的 VITE_API_BASE 与 Nginx /api/v1 反代一致性由启动脚本检查）
 */
import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const GATEWAY_PREFIX = '/api/v1'
const root = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const envPath = process.argv[2] ? resolve(process.argv[2]) : resolve(root, 'frontend/.env')

function fail(message) {
  console.error(`[check-api-base] ERROR: ${message}`)
  process.exit(1)
}

if (!existsSync(envPath)) {
  fail(`未找到前端环境配置：${envPath}`)
}

const envContent = readFileSync(envPath, 'utf8')
const matched = envContent.match(/^\s*VITE_API_BASE\s*=\s*(.+?)\s*$/m)
if (!matched) {
  fail(`配置项缺失：VITE_API_BASE 未在 ${envPath} 中定义`)
}

const apiBase = matched[1].trim().replace(/^["']|["']$/g, '')
if (apiBase.length === 0) {
  fail('VITE_API_BASE 为空，前端无法定位网关入口')
}

const basePath = new URL(apiBase, 'http://placeholder.local').pathname.replace(/\/+$/, '')
if (basePath !== GATEWAY_PREFIX) {
  fail(`VITE_API_BASE=${apiBase} 与网关统一前缀 ${GATEWAY_PREFIX} 不一致`)
}

// Nginx 部署配置由 T281 产出；缺失时显式跳过并提示，不静默通过
const nginxPath = resolve(root, 'deploy/nginx.conf')
if (!existsSync(nginxPath)) {
  console.warn(`[check-api-base] SKIP: 未发现 ${nginxPath}，暂无法核对 Nginx ${GATEWAY_PREFIX} 反代配置`)
} else {
  const nginxConf = readFileSync(nginxPath, 'utf8')
  if (!nginxConf.includes(`location ${GATEWAY_PREFIX}`)) {
    fail(`Nginx 反代缺少 location ${GATEWAY_PREFIX}，与 VITE_API_BASE 不一致`)
  }
  if (!/proxy_pass\s+https?:\/\//.test(nginxConf)) {
    fail('Nginx 反代缺少 proxy_pass，无法转发到网关')
  }
}

console.log(`[check-api-base] OK: VITE_API_BASE=${apiBase} 与网关统一前缀 ${GATEWAY_PREFIX} 一致`)
