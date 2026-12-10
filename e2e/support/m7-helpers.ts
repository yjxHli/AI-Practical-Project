import { expect, type Browser, type BrowserContext, type Page } from '@playwright/test'

/**
 * M7（报告与成果 / 模型配置 / 采集与质量）E2E 公共步骤。
 * 登录与账号创建约定沿用 e2e/m1-smoke.spec.ts；数据库隔离由 E2E_GROUP=m7 的夹具与 teardown 负责。
 */

export const E2E_ENABLED = process.env.E2E_ENABLED === '1'
export const BASE_URL = process.env.E2E_BASE_URL ?? 'http://localhost:5173'
export const ADMIN = {
  account: process.env.E2E_ACCOUNT ?? 'admin',
  password: process.env.E2E_PASSWORD ?? '123456'
}
export const SUPERADMIN = {
  account: process.env.E2E_REVIEWER_ACCOUNT ?? 'superadmin',
  password: process.env.E2E_REVIEWER_PASSWORD ?? '123456'
}
export const TEMP_PASSWORD = 'E2e12345'
export const RUN_ID = String(Date.now()).slice(-8)

export async function login(page: Page, account: string, password: string): Promise<void> {
  await page.goto('/login')
  await page.getByTestId('account').fill(account)
  await page.getByTestId('password').fill(password)
  await page.locator('form button[type="submit"]').click()
  await page.waitForURL((url) => !url.pathname.startsWith('/login'))
}

/** 新开独立浏览器上下文登录，避免多角色用例互相覆盖会话。 */
export async function newLoggedInPage(
  browser: Browser,
  account: string,
  password: string
): Promise<{ page: Page; context: BrowserContext; close: () => Promise<void> }> {
  const context = await browser.newContext({ baseURL: BASE_URL })
  const page = await context.newPage()
  await login(page, account, password)
  return { page, context, close: () => context.close() }
}

/** 从会话存储读取 JWT，用于页面内只读 API 取证（不做数据准备）。 */
export async function authToken(page: Page): Promise<string> {
  const token = await page.evaluate(() => localStorage.getItem('auth_token'))
  expect(token, '登录后应存在 auth_token').toBeTruthy()
  return token as string
}

/** 只读 API 取证：统一校验 HTTP 成功与业务码 0，失败显式抛出响应信息。 */
export async function apiGet<T>(page: Page, url: string): Promise<T> {
  const token = await authToken(page)
  const response = await page.request.get(`${BASE_URL}${url}`, {
    headers: { Authorization: `Bearer ${token}` }
  })
  const body = (await response.json()) as { code?: string; message?: string; data: T }
  expect(response.ok(), `GET ${url} 应成功：${body.message ?? response.status()}`).toBeTruthy()
  expect(body.code, `GET ${url} 业务码应为 0：${body.message ?? ''}`).toBe('0')
  return body.data
}

/** 系统管理员创建临时数据分析员/教师账号（创建即启用，无审批）。 */
export async function createTempAccount(
  page: Page,
  input: { name: string; accountName: string; roleCode: string; city: string }
): Promise<void> {
  await page.goto('/admin')
  await page.getByTestId('create-account').click()
  await page.getByTestId('field-name').fill(input.name)
  await page.getByTestId('field-account-name').fill(input.accountName)
  await page.getByTestId('field-password').fill(TEMP_PASSWORD)
  await page.getByTestId('field-employee-no').fill(input.accountName)
  await page.getByTestId('field-department').fill('计算机与软件学院')
  await page.getByTestId('field-city').fill(input.city)
  await page.getByTestId('field-role').selectOption(input.roleCode)
  await page.getByTestId('field-data-scope').selectOption('SCHOOL')
  await page.getByTestId('field-permission-note').fill('E2E-M7 临时账号')
  await page.getByTestId('save-account').click()
  await expect(page.getByTestId('account-feedback')).toContainText('账号已创建并启用')
}
