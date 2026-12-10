import { expect, test, type Browser, type Page } from '@playwright/test'

/**
 * M1 登录 / 角色权限 / 账号 / 关键操作复核 / 审计端到端冒烟（T059）。
 *
 * 运行前置：
 * 1. 前端 dev/preview、gateway、user-service 及 MySQL/Redis/RocketMQ/Nacos 已启动；
 * 2. 管理员账号默认 admin/123456，复核账号默认 superadmin/123456；
 * 3. 设置 E2E_ENABLED=1 后执行 `npx playwright test e2e/m1-smoke.spec.ts`。
 *
 * 账号说明：用例会创建 E2E 临时教师/审计员账号，并在结束时提交停用复核，不删除账号。
 * 依据：tasks.md#T059；spec.md AC-01/02/03/30/31/33/65/66/73/74/75/76/92。
 */

const E2E_ENABLED = process.env.E2E_ENABLED === '1'
const BASE_URL = process.env.E2E_BASE_URL ?? 'http://localhost:5173'
const ADMIN = {
  account: process.env.E2E_ACCOUNT ?? 'admin',
  password: process.env.E2E_PASSWORD ?? '123456'
}
const REVIEWER = {
  account: process.env.E2E_REVIEWER_ACCOUNT ?? 'superadmin',
  password: process.env.E2E_REVIEWER_PASSWORD ?? '123456'
}
const RUN_ID = String(Date.now()).slice(-8)
const TEMP_PASSWORD = 'E2e12345'

test.skip(
  !E2E_ENABLED,
  'M1 E2E 需真实全栈环境（MySQL/Redis/RocketMQ/Nacos + gateway/user-service + 前端）；设置 E2E_ENABLED=1 后执行'
)

test.use({ baseURL: BASE_URL })

async function login(page: Page, account: string, password: string): Promise<void> {
  await page.goto('/login')
  await page.getByTestId('account').fill(account)
  await page.getByTestId('password').fill(password)
  await page.locator('form button[type="submit"]').click()
}

async function newLoggedInPage(
  browser: Browser,
  account: string,
  password: string
): Promise<{ page: Page; close: () => Promise<void> }> {
  const context = await browser.newContext({ baseURL: BASE_URL })
  const page = await context.newPage()
  await login(page, account, password)
  await page.waitForURL((url) => !url.pathname.startsWith('/login'))
  return { page, close: () => context.close() }
}

async function createAccount(
  page: Page,
  input: {
    name: string
    accountName: string
    roleCode: string
    city: string
    employeeNo: string
  }
): Promise<void> {
  await page.getByTestId('create-account').click()
  await page.getByTestId('field-name').fill(input.name)
  await page.getByTestId('field-account-name').fill(input.accountName)
  await page.getByTestId('field-password').fill(TEMP_PASSWORD)
  await page.getByTestId('field-employee-no').fill(input.employeeNo)
  await page.getByTestId('field-department').fill('计算机与软件学院')
  await page.getByTestId('field-city').fill(input.city)
  await page.getByTestId('field-role').selectOption(input.roleCode)
  await page.getByTestId('field-data-scope').selectOption('SCHOOL')
  await page.getByTestId('field-permission-note').fill('E2E 临时账号')
  await page.getByTestId('save-account').click()
  await expect(page.getByTestId('account-feedback')).toContainText('账号已创建并启用')
}

async function searchAccount(page: Page, accountName: string): Promise<void> {
  await page.getByTestId('account-search').fill(accountName)
  await page.getByTestId('account-search-submit').click()
  await expect(page.locator('tbody tr').filter({ hasText: accountName })).toBeVisible()
}

async function openAudit(page: Page): Promise<void> {
  await page.goto('/admin')
  await page.getByTestId('open-audit').click()
  await page.getByTestId('audit-toggle').click()
  await expect(page.getByTestId('audit-content')).toBeVisible()
  await expect(page.getByTestId('audit-content')).toContainText('日志不可编辑与删除')
}

test('M1-01 登录、错误凭据与品牌指标（AC-01/AC-02/AC-33）', async ({ page }) => {
  const brandResponse = page.waitForResponse(
    (response) =>
      response.url().includes('/api/v1/brand/stats') &&
      response.request().method() === 'GET' &&
      response.ok()
  )
  await page.goto('/login')
  const brand = await (await brandResponse).json()

  const demandText = await page.getByTestId('stat-job-demand').innerText()
  expect(Number(demandText.replace(/\D/g, ''))).toBe(brand.data.jobDemand)
  const enterpriseText = await page.getByTestId('stat-enterprises').innerText()
  expect(Number(enterpriseText.replace(/\D/g, ''))).toBe(brand.data.enterprises)

  await page.getByTestId('account').fill(ADMIN.account)
  await page.getByTestId('password').fill('wrong-password')
  await page.locator('form button[type="submit"]').click()
  await expect(page.getByTestId('login-error')).toBeVisible()
  await expect(page).toHaveURL(/\/login/)

  await page.getByTestId('password').fill(ADMIN.password)
  await page.locator('form button[type="submit"]').click()
  await expect(page).toHaveURL(/\/dashboard/)
  await expect(page.getByTestId('current-role')).toContainText('系统管理员')
})

test('M1-02 账号创建、角色落地、账号概览与停用复核（AC-03/AC-65/AC-73/AC-74/AC-76/AC-92）', async ({
  page,
  browser
}) => {
  test.slow()
  await login(page, ADMIN.account, ADMIN.password)
  await page.waitForURL(/\/dashboard/)
  await page.goto('/admin')

  await expect(page.getByTestId('kpi-accounts')).toHaveText(/^\d+$/)
  const beforeText = await page.getByTestId('kpi-accounts').innerText()
  const beforeTotal = Number(beforeText.replace(/\D/g, ''))
  await expect(page.getByText('角色分布').first()).toBeVisible()

  const teacherAccount = `e2e_teacher_${RUN_ID}`
  await createAccount(page, {
    name: `E2E教师${RUN_ID}`,
    accountName: teacherAccount,
    roleCode: 'TEACHER',
    city: '南京',
    employeeNo: `E2E-T-${RUN_ID}`
  })
  await searchAccount(page, teacherAccount)
  const teacherRow = page.locator('tbody tr').filter({ hasText: teacherAccount })
  await expect(teacherRow).toContainText('教师')
  await expect(teacherRow).toContainText('南京')
  await expect(teacherRow).toContainText('启用')
  await page.goto('/admin')
  await expect(page.getByTestId('kpi-accounts')).toHaveText(String(beforeTotal + 1))

  const teacher = await newLoggedInPage(browser, teacherAccount, TEMP_PASSWORD)
  await expect(teacher.page.getByTestId('current-role')).toContainText('教师')
  const teacherNav = teacher.page.locator('nav.layout__nav')
  await expect(teacherNav).toContainText('课程与技能点')
  await expect(teacherNav).not.toContainText('系统管理')
  await expect(teacherNav).not.toContainText('数据导入')
  await teacher.page.goto('/import')
  await expect(teacher.page).toHaveURL(/\/dashboard/)

  const auditorAccount = `e2e_auditor_${RUN_ID}`
  await page.goto('/admin')
  await createAccount(page, {
    name: `E2E审计${RUN_ID}`,
    accountName: auditorAccount,
    roleCode: 'AUDITOR',
    city: '南京',
    employeeNo: `E2E-A-${RUN_ID}`
  })

  const auditor = await newLoggedInPage(browser, auditorAccount, TEMP_PASSWORD)
  await expect(auditor.page.getByTestId('current-role')).toContainText('审计员')
  await auditor.page.goto('/admin')
  await openAudit(auditor.page)
  await expect(auditor.page.getByTestId('audit-page-info')).toBeVisible()
  await expect(auditor.page.getByTestId('create-account')).toHaveCount(0)
  await expect(auditor.page.getByTestId('edit-account')).toHaveCount(0)
  await auditor.page.goto('/params')
  await expect(auditor.page).toHaveURL(/\/dashboard/)

  await page.goto('/admin')
  await searchAccount(page, teacherAccount)
  const [statusResponse] = await Promise.all([
    page.waitForResponse(
      (response) =>
        /\/api\/v1\/admin\/accounts\/\d+\/status$/.test(new URL(response.url()).pathname) &&
        response.request().method() === 'PUT'
    ),
    page
      .locator('tbody tr')
      .filter({ hasText: teacherAccount })
      .getByTestId('toggle-status')
      .click()
  ])
  const disableApprovalId = (await statusResponse.json()).data.approvalId as number
  await expect(page.getByTestId('account-feedback')).toContainText('停用申请已提交复核')

  const reviewer = await newLoggedInPage(browser, REVIEWER.account, REVIEWER.password)
  await reviewer.page.goto('/review')
  await reviewer.page.getByTestId(`approval-approve-${disableApprovalId}`).click()
  await expect(reviewer.page.getByTestId('approval-message')).toContainText('已复核通过')

  const deniedContext = await browser.newContext({ baseURL: BASE_URL })
  const deniedPage = await deniedContext.newPage()
  await login(deniedPage, teacherAccount, TEMP_PASSWORD)
  await expect(deniedPage.getByTestId('login-error')).toBeVisible()
  await expect(deniedPage).toHaveURL(/\/login/)

  await Promise.all([teacher.close(), auditor.close(), reviewer.close(), deniedContext.close()])
})

test('M1-03 权限矩阵只读与无业务审批入口（AC-31/AC-75）', async ({ page }) => {
  await login(page, ADMIN.account, ADMIN.password)
  await page.waitForURL(/\/dashboard/)
  await page.goto('/admin')

  await page.getByTestId('open-permission-matrix').click()
  await expect(page.getByTestId('permission-matrix')).toBeVisible()
  const permissionRows = page.locator('[data-testid^="permission-row-"]')
  expect(await permissionRows.count()).toBeGreaterThanOrEqual(17)
  const grantCells = page.locator('[data-testid^="grant-"]')
  expect(await grantCells.count()).toBeGreaterThan(0)
  for (const text of await grantCells.allInnerTexts()) {
    expect(text.trim()).toMatch(/^[✓—]$/)
  }
  expect(
    await page
      .locator('[data-testid="permission-matrix"] input, [data-testid="permission-matrix"] select, [data-testid="permission-matrix"] button')
      .count()
  ).toBe(0)

  const navText = await page.locator('nav.layout__nav').innerText()
  expect(navText).not.toContain('业务审批')
  expect(navText).not.toContain('数据审批')
})

test('M1-04 参数配置复核通过/驳回、本人不可复核与审计留痕（AC-30/AC-66/AC-92）', async ({
  page,
  browser
}) => {
  test.slow()
  await login(page, ADMIN.account, ADMIN.password)
  await page.waitForURL(/\/dashboard/)
  await page.goto('/params')
  await expect(page.getByTestId('params-panel')).toBeVisible()

  const timeoutInput = page.getByTestId('param-input-import.match.timeoutMinutes')
  const currentTimeout = (await timeoutInput.inputValue()).trim()
  const targetTimeout = currentTimeout === '45' ? '50' : '45'
  await timeoutInput.fill(targetTimeout)
  const [firstResponse] = await Promise.all([
    page.waitForResponse(
      (response) =>
        response.url().includes('/api/v1/admin/params/') && response.request().method() === 'PUT'
    ),
    page.getByTestId('params-submit').click()
  ])
  const firstApprovalId = (await firstResponse.json()).data.approvalId as number
  await expect(page.getByTestId('params-message')).toContainText(`复核单编号 ${firstApprovalId}`)

  await page.goto('/review')
  const ownRow = page.getByTestId(`approval-row-${firstApprovalId}`)
  await expect(ownRow).toBeVisible()
  await ownRow.getByTestId(`approval-approve-${firstApprovalId}`).click()
  await expect(page.getByTestId('approval-error')).toContainText('本人')

  const reviewer = await newLoggedInPage(browser, REVIEWER.account, REVIEWER.password)
  await reviewer.page.goto('/review')
  await reviewer.page.getByTestId(`approval-approve-${firstApprovalId}`).click()
  await expect(reviewer.page.getByTestId('approval-message')).toContainText('已复核通过')

  await page.goto('/params')
  await expect(page.getByTestId('params-applied')).toContainText(targetTimeout)

  const weightInput = page.getByTestId('param-input-skill.heat.frequencyWeight')
  const currentWeight = (await weightInput.inputValue()).trim()
  const targetWeight = currentWeight === '0.35' ? '0.45' : '0.35'
  await weightInput.fill(targetWeight)
  const [secondResponse] = await Promise.all([
    page.waitForResponse(
      (response) =>
        response.url().includes('/api/v1/admin/params/') && response.request().method() === 'PUT'
    ),
    page.getByTestId('params-submit').click()
  ])
  const secondApprovalId = (await secondResponse.json()).data.approvalId as number

  await reviewer.page.goto('/review')
  await reviewer.page.getByTestId(`approval-reject-${secondApprovalId}`).click()
  await reviewer.page.getByTestId('approval-reject-submit').click()
  await expect(reviewer.page.getByTestId('approval-reject-error')).toContainText('请填写驳回原因')
  await reviewer.page.getByTestId('approval-reject-comment').fill('E2E 驳回验证：保持原权重')
  await reviewer.page.getByTestId('approval-reject-submit').click()
  await expect(reviewer.page.getByTestId('approval-message')).toContainText('已驳回')

  await page.goto('/params')
  await expect(page.getByTestId('params-applied')).toContainText(currentWeight)

  await openAudit(page)
  await expect(page.getByTestId('audit-content')).toContainText('参数')
  await expect(page.getByTestId('audit-content').getByRole('button', { name: '编辑' })).toHaveCount(0)
  await expect(page.getByTestId('audit-content').getByRole('button', { name: '删除' })).toHaveCount(0)

  // 还原参数，避免影响后续环境。
  await page.goto('/params')
  await page.getByTestId('param-input-import.match.timeoutMinutes').fill('30')
  const [restoreResponse] = await Promise.all([
    page.waitForResponse(
      (response) =>
        response.url().includes('/api/v1/admin/params/') && response.request().method() === 'PUT'
    ),
    page.getByTestId('params-submit').click()
  ])
  const restoreApprovalId = (await restoreResponse.json()).data.approvalId as number
  await reviewer.page.goto('/review')
  await reviewer.page.getByTestId(`approval-approve-${restoreApprovalId}`).click()
  await expect(reviewer.page.getByTestId('approval-message')).toContainText('已复核通过')

  await reviewer.close()
})
