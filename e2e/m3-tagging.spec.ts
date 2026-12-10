import { expect, test, type Page } from '@playwright/test'

/**
 * M3 异步 AI 打标 / 标签治理 / 数据质量端到端冒烟（T149）。
 *
 * 运行前置（缺一不可）：
 * 1. MySQL（data_db/ai_db/user_db 已初始化）、Redis、RocketMQ(name-server)、Nacos 可用；
 * 2. gateway-service / user-service / data-service / ai-service 已启动；
 * 3. 前端 dev/preview 已启动；
 * 4. 安装 Playwright：`npm i -D @playwright/test && npx playwright install`；
 * 5. 夹具：`e2e/fixtures/m2-sample-jobs.xlsx`；
 * 6. 数据分析员账号（E2E_ACCOUNT/E2E_PASSWORD）；数据质量用例另需 E2E_RECORD_ID。
 *
 * 执行：
 *   $env:E2E_ENABLED="1"; $env:E2E_BASE_URL="http://localhost:5173"
 *   $env:E2E_ACCOUNT="<账号>"; $env:E2E_PASSWORD="<密码>"; $env:E2E_RECORD_ID="<记录ID>"
 *   npx playwright test e2e/m3-tagging.spec.ts
 *
 * 注意：未设置 E2E_ENABLED=1 时全部用例显式跳过；跳过不等于通过。
 * 依据：tasks.md#T149；plan.md#6.1 M3；spec.md AC-08/09/10/11/12/13/57/58/59/67/84/85、INV-03/04/09。
 */

const E2E_ENABLED = process.env.E2E_ENABLED === '1'
const ACCOUNT = process.env.E2E_ACCOUNT
const PASSWORD = process.env.E2E_PASSWORD
const RECORD_ID = process.env.E2E_RECORD_ID

const SAMPLE_FILE = process.env.E2E_SAMPLE_FILE ?? 'e2e/fixtures/m2-sample-jobs.xlsx'

test.skip(
  !E2E_ENABLED,
  'M3 E2E 需真实全栈环境（MySQL/Redis/RocketMQ/Nacos + 服务 + 前端）；设置 E2E_ENABLED=1 后执行'
)
test.skip(
  E2E_ENABLED && (!ACCOUNT || !PASSWORD),
  'M3 E2E 需数据分析员账号：设置 E2E_ACCOUNT / E2E_PASSWORD'
)

test.use({ baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:5173' })

async function login(page: Page): Promise<void> {
  await page.goto('/login')
  await page.getByTestId('account').fill(ACCOUNT as string)
  await page.getByTestId('password').fill(PASSWORD as string)
  await page.locator('form button[type="submit"]').click()
  await page.waitForURL((url) => !url.pathname.startsWith('/login'))
}

/** 导入一批样例数据，等待异步打标完成，进入结果面板。 */
async function importAndWaitTagging(page: Page): Promise<void> {
  test.slow()
  await page.goto('/import')
  await page.getByTestId('file-input').setInputFiles(SAMPLE_FILE)
  await expect(page.getByTestId('file-parse-info')).toBeVisible()
  await page.getByTestId('to-mapping').click()
  await expect(page.getByTestId('step-mapping')).toBeVisible()
  await expect(page.locator('[data-testid^="mapping-target-"]').first()).toBeVisible()
  const taskCode = (await page.getByTestId('mapping-task-code').innerText()).match(/IMP-\d+-\d+/)?.[0]
  expect(taskCode).toBeTruthy()

  const industryInputs = page.locator('[data-testid^="industry-input-"]')
  for (let i = 0; i < (await industryInputs.count()); i += 1) {
    const input = industryInputs.nth(i)
    if (!(await input.inputValue())) {
      await input.fill('互联网')
    }
  }
  await page.getByTestId('save-mapping').click()
  await page.getByTestId('start-validation').click()
  await expect(page.getByTestId('step-validate')).toBeVisible()
  await expect(page.getByTestId('step-validate')).toContainText('数据校验已完成')

  // 打标为异步任务且任务列表不自动刷新：主动触发查询直至状态“已完成”，
  // 再通过分页重新拉取同批次结果，避免结果面板缓存“标注进行中”占位（AC-80/INV-09）。
  await expect
    .poll(
      async () => {
        await page.getByTestId('task-search-submit').click()
        return page
          .locator('[data-testid^="task-row-"]')
          .filter({ hasText: taskCode as string })
          .locator('span[data-testid^="status-"]')
          .first()
          .innerText()
      },
      { timeout: 180_000, intervals: [2_000, 3_000, 5_000] }
    )
    .toBe('已完成')

  // 结果面板在打标完成后自动刷新，无需手动分页。
  await expect(page.getByTestId('result-scope')).toContainText('本次导入批次')
  await expect(page.getByTestId('stat-total')).toBeVisible()
  await expect(page.getByTestId('quality-tag-normalization')).not.toContainText('标注进行中')
}

test('M3-01 导入→异步打标→结果面板质量指标与任务列表（AC-57/AC-58/INV-09）', async ({ page }) => {
  await login(page)
  await importAndWaitTagging(page)

  const totalText = await page.getByTestId('stat-total').innerText()
  const total = Number(totalText.replace(/\D/g, ''))
  expect(total).toBeGreaterThan(0)

  await page.goto('/import')
  const firstTask = page.locator('[data-testid^="task-row-"]').first()
  await expect(firstTask).toBeVisible()
  await expect(firstTask).toContainText(/已完成/)
})

test('M3-02 标签列表搜索/筛选 + 新建“工具”类标签即刻生效（AC-08）', async ({ page }) => {
  await login(page)
  await page.goto('/admin')

  const rows = page.locator('[data-testid^="tag-row-"]')
  await expect(rows.first()).toBeVisible()

  await page.getByTestId('tag-search-keyword').fill('')
  await page.getByTestId('tag-search').click()
  await expect(rows.first()).toBeVisible()

  const code = `E2E-TAG-${Date.now()}`
  await page.getByTestId('tag-create').click()
  await page.getByTestId('tag-form-code').fill(code)
  await page.getByTestId('tag-form-name').fill('E2E 工具标签')
  await page.getByTestId('tag-form-type').selectOption('工具')
  await page.getByTestId('tag-form-category').fill('E2E')
  await page.getByTestId('tag-form-status').selectOption('ACTIVE')
  await page.getByTestId('tag-save').click()

  const message = page.getByTestId('tag-message')
  await expect(message).toContainText('已保存')
  await expect(message).toContainText('即刻生效')
  // 列表分页展示，按新编码检索以验证“即刻生效”并定位新标签。
  await page.getByTestId('tag-search-keyword').fill(code)
  await page.getByTestId('tag-search').click()
  await expect(page.locator('[data-testid^="tag-row-"]').filter({ hasText: code })).toBeVisible()
})

test('M3-03 合并标签：显式指定保留标签并记录版本（AC-67）', async ({ page }) => {
  await login(page)
  await page.goto('/admin')

  const selectable = page.locator('[data-testid^="tag-select-"]')
  await expect(selectable.first()).toBeVisible({ timeout: 30_000 })
  if ((await selectable.count()) < 2) {
    test.skip(true, '标签数据不足两个，无法执行合并（需先完成不少于两个标签的批次）')
  }
  await selectable.nth(0).check()
  await selectable.nth(1).check()
  await page.getByTestId('tag-merge-keep').selectOption({ index: 1 })
  await page.getByTestId('tag-merge-confirm').click()

  await expect(page.getByTestId('tag-message')).toContainText('合并成功')

  await page.locator('[data-testid^="tag-versions-"]').first().click()
  await expect(page.locator('[data-testid^="tag-version-"]').first()).toBeVisible()
})

test('M3-04 标签映射校正：未映射标签显式展示并可校正，校正记录可见（AC-09/AC-10/INV-03）', async ({ page }) => {
  await login(page)
  await page.goto('/admin')

  await expect(page.getByTestId('mapping-panel')).toBeVisible({ timeout: 30_000 })
  const unmappedRow = page.locator('[data-testid^="mapping-row-"]').first()
  await expect(
    unmappedRow.or(page.getByText('暂无未映射标签'))
  ).toBeVisible({ timeout: 30_000 })
  if (!(await unmappedRow.count())) {
    test.skip(true, '当前无未映射标签（需构造未映射批次后执行）')
  }
  await expect(unmappedRow).toContainText('未映射')

  const select = page.locator('[data-testid^="mapping-select-"]').first()
  const options = await select.locator('option').all()
  if (options.length < 2) {
    test.skip(true, '无可选标准标签，无法执行校正')
  }
  await select.selectOption({ index: 1 })
  await page.locator('[data-testid^="mapping-correct-"]').first().click()

  await expect(page.getByTestId('mapping-message')).toContainText('校正结果已生效')
  await expect(page.locator('[data-testid^="mapping-record-"]').first()).toBeVisible()
})

test('M3-05 数据质量管理：编辑/重复标记/岗位族校正并提示审计留痕（AC-59/AC-13）', async ({ page }) => {
  if (!RECORD_ID) {
    test.skip(true, '需设置 E2E_RECORD_ID（正式表岗位记录 ID）后执行')
  }
  await login(page)
  await page.goto('/data-quality')

  await page.getByTestId('dq-record-id').fill(RECORD_ID as string)
  await page.getByTestId('dq-locate').click()
  await expect(page.getByTestId('dq-trace')).toBeVisible()

  await page.getByTestId('dq-form-company').fill('E2E 公司')
  await page.getByTestId('dq-form-job').fill('E2E 岗位')
  await page.getByTestId('dq-form-city').fill('南京')
  await page.getByTestId('dq-form-date').fill('2026-11-29')
  await page.getByTestId('dq-save').click()
  await expect(page.getByTestId('dq-message')).toContainText('审计')

  await page.getByTestId('dq-duplicate').check()
  await page.getByTestId('dq-duplicate-save').click()
  await expect(page.getByTestId('dq-message')).toContainText('审计')
  await page.getByTestId('dq-duplicate').uncheck()
  await page.getByTestId('dq-duplicate-save').click()
  await expect(page.getByTestId('dq-message')).toContainText('重新进入统计')

  await page.getByTestId('dq-job-family').selectOption('DATA_AI')
  await page.getByTestId('dq-job-family-save').click()
  await expect(page.getByTestId('dq-message')).toContainText('以人工结果为准')
})

test('M3-06 不变量界面证据：AI 标记不可修改 + 原始标签保留 + 三类标签（INV-03/INV-04/AC-11）', async ({ page }) => {
  await login(page)

  await page.goto('/data-quality')
  await expect(page.getByTestId('dq-ai-readonly')).toContainText('不可人工修改')
  await expect(page.getByTestId('dq-ai-collab')).toHaveCount(0)
  await expect(page.getByTestId('dq-soft-digital-cloud')).toHaveCount(0)

  await page.goto('/admin')
  await page.getByTestId('tag-create').click()
  const typeOptions = await page.getByTestId('tag-form-type').locator('option').allInnerTexts()
  expect(typeOptions).toEqual(expect.arrayContaining(['技能', '工具', '工程能力']))
})
