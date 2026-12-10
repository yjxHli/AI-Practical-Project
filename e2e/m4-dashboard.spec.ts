import { expect, test, type Page } from '@playwright/test'

/**
 * M4 产业数据看板端到端冒烟（T187）。
 *
 * 运行前置：
 * 1. 前端 dev/preview、gateway、data-service 及 MySQL/Redis/RocketMQ/Nacos 已启动；
 * 2. 管理员账号默认 admin/123456（所在城市用于【本地】城市判定）；
 * 3. 设置 E2E_ENABLED=1 后执行 `npx playwright test e2e/m4-dashboard.spec.ts`。
 *
 * 依据：tasks.md#T187；spec.md AC-14~20/33/34/35/37/38/40/72/96/97。
 */

const E2E_ENABLED = process.env.E2E_ENABLED === '1'
const ACCOUNT = process.env.E2E_ACCOUNT ?? 'admin'
const PASSWORD = process.env.E2E_PASSWORD ?? '123456'

test.skip(
  !E2E_ENABLED,
  'M4 E2E 需真实全栈环境（MySQL/Redis/RocketMQ/Nacos + gateway/data-service + 前端）；设置 E2E_ENABLED=1 后执行'
)

test.use({ baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:5173' })

async function login(page: Page): Promise<void> {
  await page.goto('/login')
  await page.getByTestId('account').fill(ACCOUNT)
  await page.getByTestId('password').fill(PASSWORD)
  await page.locator('form button[type="submit"]').click()
  await page.waitForURL(/\/dashboard/)
}

function numericText(text: string): number {
  return Number(text.replace(/\D/g, ''))
}

test('M4-01 默认周期与四张指标卡、新兴预警（AC-15/AC-16/AC-17/AC-18/AC-19/AC-34/AC-72）', async ({
  page
}) => {
  test.slow()
  await login(page)

  await expect(page.getByTestId('dashboard-current-view')).toBeVisible()
  await expect(page.getByTestId('dashboard-ai-status')).not.toHaveText('')
  await expect(page.getByTestId('stat-card-job-demand')).toBeVisible()
  expect(numericText(await page.getByTestId('job-demand-total').innerText())).toBeGreaterThan(0)
  await expect(page.getByTestId('job-demand-yoy')).toHaveText(/\d+\.\d%|无法计算/)
  await expect(page.getByTestId('job-demand-pop')).toHaveText(/\d+\.\d%|无法计算/)

  await expect(page.getByTestId('skill-heat-distinct')).toBeVisible()
  await expect(page.getByTestId('ai-collab-total')).toBeVisible()
  await expect(page.getByTestId('coverage-companies')).toBeVisible()
  await expect(page.getByTestId('coverage-cities')).toBeVisible()

  await expect(page.getByTestId('emerging-warnings-card')).toBeVisible()
  const warningItems = page.locator('[data-testid="emerging-warning-item"]')
  if ((await warningItems.count()) === 0) {
    await expect(
      page.getByTestId('emerging-warnings-empty').or(page.getByTestId('emerging-warnings-unavailable'))
    ).toBeVisible()
  } else {
    expect(await warningItems.count()).toBeLessThanOrEqual(4)
    await expect(warningItems.first().getByTestId('emerging-warning-level')).toBeVisible()
    await expect(warningItems.first().getByTestId('emerging-warning-growth')).toHaveText(/\+\d+\.\d%|无法计算/)
  }

  await expect(page.locator('body')).not.toContainText('AI 分析洞察')
})

test('M4-02 三维筛选联动与趋势范围（AC-14/AC-34/AC-35）', async ({ page }) => {
  test.slow()
  await login(page)

  await page.getByTestId('dashboard-filter-jobFamily').selectOption('PRODUCT_DESIGN')
  await page.getByTestId('dashboard-apply-filter').click()
  await expect(page.getByTestId('dashboard-current-view')).toContainText('产品设计')

  await page.getByTestId('dashboard-trend-range').selectOption('year')
  await expect(page.getByTestId('job-trend-scope')).toContainText('年度')
  await expect(
    page.getByTestId('job-trend-chart').or(page.getByTestId('job-trend-empty'))
  ).toBeVisible()

  await page.getByTestId('dashboard-trend-range').selectOption('month')
  await expect(page.getByTestId('job-trend-scope')).toContainText('月度')
})

test('M4-03 技能排行查看全部、区域本地标签与下钻（AC-40/AC-96/AC-97）', async ({ page }) => {
  test.slow()
  await login(page)

  const rankingItems = page.locator('[data-testid="skill-ranking-item"]')
  await expect(page.getByTestId('bottom-card-skill-ranking')).toBeVisible()
  if ((await rankingItems.count()) === 0) {
    await expect(page.getByTestId('skill-ranking-empty')).toBeVisible()
  } else {
    await expect(rankingItems.first()).toBeVisible()
  }

  await page.getByTestId('skill-ranking-view-all').click()
  await expect(page).toHaveURL(/\/analysis/)
  await expect(page).toHaveURL(/tab=skill-heat/)
  await expect(page.getByTestId('analysis-scope')).toBeVisible()

  await page.goto('/dashboard')
  const cityItems = page.locator('[data-testid="region-city"]')
  await expect(page.getByTestId('bottom-card-region')).toBeVisible()
  expect(await cityItems.count()).toBeGreaterThan(0)
  expect(await cityItems.count()).toBeLessThanOrEqual(6)
  // 【本地】仅在当前账号城市进入 TOP6 时出现；未进入时不应伪造标签。
  const localCount = await page.getByTestId('region-local').count()
  if (localCount > 0) {
    await expect(page.getByTestId('region-local').first()).toBeVisible()
  }
  await expect(page.getByTestId('region-conclusion')).toContainText('需求核心')

  // AC-97 本地判定接口核对：把榜单城市作为当前城市传入时应命中 local=true。
  const token = await page.evaluate(() => localStorage.getItem('auth_token') ?? '')
  const apiBase = process.env.E2E_API_BASE ?? 'http://localhost:8080'
  const latestResponse = await page.request.get(`${apiBase}/api/v1/dashboard/latest-period`, {
    headers: { Authorization: `Bearer ${token}` }
  })
  const latest = (await latestResponse.json()).data as {
    periodType: string
    periodValue: string
  }
  const firstCity = await page.locator('[data-testid="region-city-link"]').first().innerText()
  const regionResponse = await page.request.get(`${apiBase}/api/v1/dashboard/region-comparison`, {
    headers: { Authorization: `Bearer ${token}` },
    params: {
      periodType: latest.periodType,
      periodValue: latest.periodValue,
      city: firstCity
    }
  })
  const region = (await regionResponse.json()).data as {
    cities: Array<{ city: string; local: boolean }>
  }
  expect(region.cities.some((city) => city.local)).toBe(true)

  const firstCityLink = page.locator('[data-testid="region-city-link"]').first()
  await expect(firstCityLink).toBeVisible()
  await firstCityLink.click()
  await expect(page).toHaveURL(/\/analysis/)
  await expect(page).toHaveURL(/city=/)
  await expect(page.getByTestId('analysis-scope')).toBeVisible()
})

test('M4-04 岗位需求明细列口径、数据质量与导出（AC-37/AC-38/AC-20）', async ({ page }) => {
  test.slow()
  await login(page)

  const rows = page.locator('[data-testid="job-detail-row"]')
  await expect(page.getByTestId('bottom-card-job-details')).toBeVisible()
  await expect(rows.first()).toBeVisible()
  expect(await rows.count()).toBeGreaterThan(0)
  const counts = (await page.getByTestId('job-detail-count').allInnerTexts()).map(numericText)
  for (let index = 1; index < counts.length; index += 1) {
    expect(counts[index - 1]).toBeGreaterThanOrEqual(counts[index] ?? 0)
  }
  for (const yoy of await page.getByTestId('job-detail-yoy').allInnerTexts()) {
    expect(yoy.trim()).toMatch(/-?\d+\.\d%|无法计算/)
  }
  await expect(page.getByTestId('job-detail-shortage')).toHaveCount(0)
  await expect(page.getByTestId('job-detail-status')).toHaveCount(0)
  await expect(page.getByTestId('bottom-card-job-details')).not.toContainText('紧缺指数')
  await expect(page.getByTestId('bottom-card-job-details')).not.toContainText('重点岗位')

  await expect(page.getByTestId('quality-subtitle')).toContainText('数据来源：导入')
  await expect(page.getByTestId('quality-score')).toHaveText(/\d+\.\d%|无法计算/)
  expect(await page.locator('[data-testid="quality-channel"]').count()).toBe(3)

  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.getByTestId('dashboard-export-excel').click()
  ])
  expect(download.suggestedFilename()).toMatch(/\.xlsx$/)
})
