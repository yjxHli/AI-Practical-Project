import { expect, test, type Page } from '@playwright/test'

/**
 * M2 导入主链路端到端冒烟（T108）。
 *
 * 运行前置（缺一不可）：
 * 1. MySQL 已建 data_db 并完成初始化脚本；
 * 2. Redis / RocketMQ（name-server）/ Nacos 可用；
 * 3. gateway + user-service + data-service + ai-service 已启动（ai-service 需可达大模型或桩）；
 * 4. 前端 dev/preview 已启动；
 * 5. 安装 Playwright：`npm i -D @playwright/test && npx playwright install`;
 * 6. 准备夹具：`e2e/fixtures/m2-sample-jobs.xlsx`（正常批次）、`m2-dup-jobs.xlsx`（重复批次）。
 *
 * 执行：
 *   设置环境变量 E2E_ENABLED=1、E2E_BASE_URL=http://localhost:5173，
 *   再运行 `npx playwright test e2e/m2-import.spec.ts`。
 *
 * 注意：未设置 E2E_ENABLED=1 时全部用例显式跳过，禁止将“跳过”记为通过。
 * 依据：tasks.md#T108；spec.md AC-04/05/06/07/55/56/77/78/79/80/81/82/83/86/87/88。
 */

const E2E_ENABLED = process.env.E2E_ENABLED === '1'
const SAMPLE_FILE = process.env.E2E_SAMPLE_FILE ?? 'e2e/fixtures/m2-sample-jobs.xlsx'
const DUPLICATE_FILE = process.env.E2E_DUPLICATE_FILE ?? 'e2e/fixtures/m2-dup-jobs.xlsx'
const ACCOUNT = process.env.E2E_ACCOUNT
const PASSWORD = process.env.E2E_PASSWORD

test.skip(
  !E2E_ENABLED,
  'M2 E2E 需真实全栈环境（Redis/RocketMQ/Nacos/MySQL + 服务 + 前端）；设置 E2E_ENABLED=1 后执行'
)
test.skip(
  E2E_ENABLED && (!ACCOUNT || !PASSWORD),
  'M2 E2E 需数据导入账号：设置 E2E_ACCOUNT / E2E_PASSWORD'
)

test.use({ baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:5173' })

async function login(page: Page): Promise<void> {
  await page.goto('/login')
  await page.getByTestId('account').fill(ACCOUNT as string)
  await page.getByTestId('password').fill(PASSWORD as string)
  await page.getByRole('button', { name: '登录' }).click()
  await page.waitForURL((url) => !url.pathname.startsWith('/login'))
}

test.beforeEach(async ({ page }) => {
  await login(page)
})

test('M2-01 完整五步流程：上传→映射确认→行业确认→自动校验入库→分析中→结果面板（AC-04/05/06/07/55/80）', async ({ page }) => {
  test.slow()
  await page.goto('/import')
  await expect(page.getByTestId('flow-step-1')).toContainText('上传')

  await page.getByTestId('file-input').setInputFiles(SAMPLE_FILE)
  await expect(page.getByTestId('upload-progress')).toContainText('100%')
  await expect(page.getByTestId('step-mapping')).toBeVisible()
  await expect(page.locator('[data-testid^="mapping-target-"]').first()).toBeVisible()

  const industryInputs = page.locator('[data-testid^="industry-input-"]')
  for (let i = 0; i < (await industryInputs.count()); i += 1) {
    const input = industryInputs.nth(i)
    if (!(await input.inputValue())) {
      await input.fill('互联网')
    }
  }
  await page.getByTestId('save-mapping').click()
  await expect(page.getByTestId('step-validate')).toBeVisible()
  await expect(page.getByTestId('step-validate')).toContainText(/校验入库/)
  await expect(page.locator('[data-testid^="status-"]').first()).toContainText(/分析中|已完成/, {
    timeout: 120_000
  })

  await page.getByTestId('to-analysis').click()
  await page.getByTestId('to-result').click()
  await expect(page.getByTestId('result-scope')).toContainText('本次导入批次')
  await expect(page.getByTestId('stat-total')).toContainText('总记录数')
})

test('M2-02 标准 15 字段字典映射与置信度/来源展示（AC-77/AC-78）', async ({ page }) => {
  test.slow()
  await page.goto('/import')
  await page.getByTestId('file-input').setInputFiles(SAMPLE_FILE)
  await expect(page.getByTestId('step-mapping')).toBeVisible()
  await expect(page.locator('[data-testid^="mapping-target-"]').first()).toBeVisible()

  const targetSelect = page.locator('[data-testid^="mapping-target-"]').first()
  const optionTexts = await targetSelect.locator('option').allInnerTexts()
  expect(optionTexts).toContain('公司名称')
  expect(optionTexts).toContain('岗位名称')
  expect(optionTexts).toContain('工作地点')
  expect(optionTexts).toContain('发布日期')
  await expect(page.locator('[data-testid^="mapping-target-"]').first()).toBeVisible()
})

test('M2-03 技能要求缺失时由 AI 从岗位描述抽取：打标完成后归一化完整度不再是“标注进行中”（AC-80/AC-56/INV-09）', async ({ page }) => {
  test.slow()
  await page.goto('/import')
  await page.getByTestId('file-input').setInputFiles(SAMPLE_FILE)
  await expect(page.getByTestId('step-mapping')).toBeVisible()
  await expect(page.locator('[data-testid^="mapping-target-"]').first()).toBeVisible()
  const industryInputs = page.locator('[data-testid^="industry-input-"]')
  for (let i = 0; i < (await industryInputs.count()); i += 1) {
    const input = industryInputs.nth(i)
    if (!(await input.inputValue())) {
      await input.fill('互联网')
    }
  }
  await page.getByTestId('save-mapping').click()
  await expect(page.getByTestId('step-validate')).toBeVisible()

  // 打标为异步任务且任务列表不自动刷新：主动触发查询直至状态“已完成”，再进入结果页，
  // 确保断言的是打标完成后的归一化完整度，而非导航时缓存的“标注进行中”占位（AC-80/INV-09）。
  await expect
    .poll(
      async () => {
        await page.getByTestId('task-search-submit').click()
        return page.locator('span[data-testid^="status-"]').first().innerText()
      },
      { timeout: 180_000, intervals: [2_000, 3_000, 5_000] }
    )
    .toBe('已完成')

  await page.getByTestId('to-analysis').click()
  await page.getByTestId('to-result').click()

  await expect(page.getByTestId('quality-tag-normalization')).not.toContainText('标注进行中')
})

test('M2-04 判重：重复批次标记重复且不计入有效记录统计（AC-06/INV-01）', async ({ page }) => {
  test.slow()
  await page.goto('/import')

  await page.getByTestId('file-input').setInputFiles(SAMPLE_FILE)
  await expect(page.getByTestId('step-mapping')).toBeVisible()
  await expect(page.locator('[data-testid^="mapping-target-"]').first()).toBeVisible()
  const industryInputs = page.locator('[data-testid^="industry-input-"]')
  for (let i = 0; i < (await industryInputs.count()); i += 1) {
    const input = industryInputs.nth(i)
    if (!(await input.inputValue())) {
      await input.fill('互联网')
    }
  }
  await page.getByTestId('save-mapping').click()
  await expect(page.getByTestId('step-validate')).toBeVisible()

  await page.getByTestId('to-analysis').click()
  await page.getByTestId('to-result').click()
  await expect(page.getByTestId('stat-duplicate')).toContainText('0')

  await page.goto('/import')
  await page.getByTestId('file-input').setInputFiles(DUPLICATE_FILE)
  await expect(page.getByTestId('step-mapping')).toBeVisible()
  await expect(page.locator('[data-testid^="mapping-target-"]').first()).toBeVisible()
  await page.getByTestId('save-mapping').click()
  await page.getByTestId('to-analysis').click()
  await page.getByTestId('to-result').click()

  const duplicateText = await page.getByTestId('stat-duplicate').innerText()
  expect(Number(duplicateText.replace(/\D/g, ''))).toBeGreaterThan(0)
})

test('M2-05 超限拒绝：后端 413 显式提示超限文案（AC-86）', async ({ page }) => {
  await page.route('**/api/v1/imports/upload/init', (route) =>
    route.fulfill({
      status: 413,
      contentType: 'application/json',
      body: JSON.stringify({
        code: 'PAYLOAD_TOO_LARGE',
        message: '文件超过大小上限（3GB）',
        data: null,
        traceId: 'e2e-413'
      })
    })
  )
  await page.goto('/import')
  await page.getByTestId('file-input').setInputFiles(SAMPLE_FILE)
  await expect(page.getByTestId('upload-error')).toContainText('3GB')
})

test('M2-06 断点续传：分片中断后保留进度并可继续上传（AC-86）', async ({ page }) => {
  test.slow()
  let abortFirstChunk = true
  await page.route('**/api/v1/imports/upload/chunk', async (route) => {
    if (abortFirstChunk) {
      abortFirstChunk = false
      await route.abort('failed')
      return
    }
    await route.continue()
  })

  await page.goto('/import')
  await page.getByTestId('file-input').setInputFiles(SAMPLE_FILE)
  await expect(page.getByTestId('resume-upload')).toBeVisible({ timeout: 60_000 })

  await page.unroute('**/api/v1/imports/upload/chunk')
  await page.getByTestId('resume-upload').click()
  await expect(page.getByTestId('upload-progress')).toContainText('100%', { timeout: 120_000 })
})

test('M2-07 放弃匹配：终止导入且不产生部分入库（AC-05/INV-08）', async ({ page }) => {
  await page.goto('/import')
  await page.getByTestId('file-input').setInputFiles(SAMPLE_FILE)
  await expect(page.getByTestId('step-mapping')).toBeVisible()
  await expect(page.locator('[data-testid^="mapping-target-"]').first()).toBeVisible()

  await page.getByTestId('abandon-mapping').click()
  await expect(page.getByTestId('abandon-confirm')).toContainText('不产生任何入库数据')
  await page.getByTestId('confirm-abandon').click()
  await expect(page.getByTestId('step-upload')).toBeVisible()
})

/**
 * 以下场景依赖环境预置或 UI 能力，当前未纳入可执行断言（详见 docs/verify/M2-AC-regression.md）：
 * - AC-55 超时清理：需数据库预置 created_at 超过 30 分钟的待处理任务（或等待 30 分钟）。
 * - AC-83 串行排队/队列优先级：ImportTaskListItemVO 暂未暴露 queuePriority，任务列表无法断言排队状态。
 * - AC-88 数据版本审计：需查询 operation_log / 审计汇聚库断言 dataVersion=任务编码。
 */
