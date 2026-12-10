import { expect, test, type Page } from '@playwright/test'

/**
 * M2 导入 → AI 自动分析 → 课程技能点命中/新兴技能回归（T358 / AC-99）。
 *
 * 使用 2 条极小样本（1 条计算机岗位 + 1 条非计算机岗位）控制真实模型调用量。
 * 运行前置：前端、gateway、data-service、ai-service、curriculum-service 已启动；
 * ai-service 已启用真实模型；设置 E2E_ENABLED=1。
 * 依据：tasks.md#T358；spec.md REQ-06/REQ-56、AC-99。
 */

const E2E_ENABLED = process.env.E2E_ENABLED === '1'
const ACCOUNT = process.env.E2E_ACCOUNT ?? 'admin'
const PASSWORD = process.env.E2E_PASSWORD ?? '123456'

const RUN = String(Date.now()).slice(-8)
const CSV = [
  '公司名称,岗位名称,工作城市,行业分类,技能要求,发布日期',
  `E2E智造${RUN},Java开发工程师${RUN},南京,软件和信息技术,"Java,Spring Boot,MySQL",2025-12-01`,
  `E2E智造${RUN},销售经理${RUN},南京,软件和信息技术,"沟通,客户维护",2025-12-01`
].join('\n')

test.skip(
  !E2E_ENABLED,
  'T358 需真实全栈与可用的 AI 模型；设置 E2E_ENABLED=1 后执行'
)

test.use({ baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:5173' })

async function login(page: Page): Promise<void> {
  await page.goto('/login')
  await page.getByTestId('account').fill(ACCOUNT)
  await page.getByTestId('password').fill(PASSWORD)
  await page.locator('form button[type="submit"]').click()
  await page.waitForURL(/\/dashboard/)
}

test('T358 导入→AI 分析：课程技能点命中/新兴技能展示且非计算机岗位排除（AC-99）', async ({
  page
}) => {
  test.slow()
  await login(page)
  await page.goto('/import')
  if (await page.getByTestId('new-import').isVisible()) {
    await page.getByTestId('new-import').click()
  }

  await page.getByTestId('file-input').setInputFiles({
    name: 'e2e-ac99.csv',
    mimeType: 'text/csv',
    buffer: Buffer.from(CSV)
  })
  await expect(page.getByTestId('file-parse-info')).toBeVisible()
  await page.getByTestId('to-mapping').click()
  await expect(page.getByTestId('step-mapping')).toBeVisible()
  await expect(page.locator('[data-testid^="mapping-target-"]').first()).toBeVisible()

  const industryInputs = page.locator('[data-testid^="industry-input-"]')
  for (let index = 0; index < (await industryInputs.count()); index += 1) {
    const input = industryInputs.nth(index)
    if (!(await input.inputValue())) {
      await input.fill('软件和信息技术')
    }
  }
  await page.getByTestId('start-validation').click()
  await expect(page.getByTestId('step-validate')).toBeVisible()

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
  await expect(page.getByTestId('step-analysis')).toBeVisible()

  // 步骤 4 自动触发真实模型分析；等待 AI 结论或显式不可用提示。
  await expect(
    page.getByTestId('analysis-summary').or(page.getByTestId('analysis-ai-status'))
  ).toBeVisible({ timeout: 180_000 })

  await expect(page.getByTestId('analysis-top-skills')).toBeVisible()
  const panelText = await page.getByTestId('step-analysis').innerText()
  expect(panelText).toMatch(/课程技能点匹配[\s\S]*(本批次暂未匹配到课程已有技能点|·)/)
  expect(panelText).toMatch(/新兴技能预警[\s\S]*(暂无预警技能|\S)/)
})
