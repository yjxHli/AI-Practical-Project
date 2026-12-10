import { expect, test, type Page } from '@playwright/test'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'

/**
 * M2 浏览器端解析阈值回归（T355 / AC-100）。
 *
 * 覆盖：≤50MB 本地解析预览、>50MB 转后台提示、解析异常兜底、控制台 0 错误。
 * 运行前置：前端 dev/preview、gateway、data-service 已启动；设置 E2E_ENABLED=1。
 * 依据：tasks.md#T355；spec.md NFR-12、AC-100；plan.md#3.79.0。
 */

const E2E_ENABLED = process.env.E2E_ENABLED === '1'
const ACCOUNT = process.env.E2E_ACCOUNT ?? 'admin'
const PASSWORD = process.env.E2E_PASSWORD ?? '123456'
const SAMPLE_FILE = process.env.E2E_SAMPLE_FILE ?? 'e2e/fixtures/m2-sample-jobs.xlsx'

test.skip(
  !E2E_ENABLED,
  'T355 需真实全栈环境（前端 + gateway/data-service）；设置 E2E_ENABLED=1 后执行'
)

test.use({ baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:5173' })

async function login(page: Page): Promise<void> {
  await page.goto('/login')
  await page.getByTestId('account').fill(ACCOUNT)
  await page.getByTestId('password').fill(PASSWORD)
  await page.locator('form button[type="submit"]').click()
  await page.waitForURL(/\/dashboard/)
  await page.goto('/import')
  if (await page.getByTestId('new-import').isVisible()) {
    await page.getByTestId('new-import').click()
  }
  await expect(page.getByTestId('flow-step-1')).toBeVisible()
}

function collectConsoleErrors(page: Page, errors: string[]): void {
  page.on('console', (message) => {
    if (message.type() === 'error') {
      errors.push(message.text())
    }
  })
  page.on('pageerror', (error) => errors.push(error.message))
}

test('T355-01 ≤50MB 文件浏览器本地解析并展示行列与必填字段（AC-100）', async ({ page }) => {
  const errors: string[] = []
  collectConsoleErrors(page, errors)
  await login(page)

  await page.getByTestId('file-input').setInputFiles(SAMPLE_FILE)
  await expect(page.getByTestId('file-parse-info')).toBeVisible()
  await expect(page.getByTestId('file-parse-info')).toContainText('已识别')
  await expect(page.getByTestId('file-parse-info')).toContainText(/必填字段齐全|缺少必填字段/)
  expect(errors).toEqual([])
})

test('T355-02 >50MB 文件停止本地解析并提示转后台处理（AC-100）', async ({ page }) => {
  const largeFile = path.join(os.tmpdir(), `e2e-large-import-${Date.now()}.csv`)
  fs.writeFileSync(largeFile, Buffer.alloc(50 * 1024 * 1024 + 1024, 'a'))
  try {
    const errors: string[] = []
    collectConsoleErrors(page, errors)
    await login(page)

    await page.getByTestId('file-input').setInputFiles(largeFile)
    await expect(page.getByTestId('file-parse-limit')).toBeVisible()
    await expect(page.getByTestId('file-parse-limit')).toContainText('解析由后台处理')
    await expect(page.getByTestId('file-parse-info')).toHaveCount(0)
    expect(errors).toEqual([])
  } finally {
    fs.rmSync(largeFile, { force: true })
  }
})

test('T355-03 解析异常显式兜底提示，不伪造成功（AC-100）', async ({ page }) => {
  const errors: string[] = []
  collectConsoleErrors(page, errors)
  await login(page)

  await page.getByTestId('file-input').setInputFiles({
    name: 'broken.json',
    mimeType: 'application/json',
    buffer: Buffer.from('{bad json')
  })
  await expect(page.getByTestId('file-parse-error')).toBeVisible()
  await expect(page.getByTestId('file-parse-error')).toContainText('前端解析受限')
  await expect(page.getByTestId('file-parse-info')).toHaveCount(0)
  expect(errors).toEqual([])
})
