import { expect, test } from '@playwright/test'
import {
  ADMIN,
  BASE_URL,
  E2E_ENABLED,
  RUN_ID,
  TEMP_PASSWORD,
  apiGet,
  createTempAccount,
  login,
  newLoggedInPage
} from './support/m7-helpers'

/**
 * M7 报告与成果：报告库/在线阅读、年度统计与关键结论、近三年成效、成果台账、报告编制。
 * 依据：spec.md AC-32/60/61/62/64；plan.md#3.2 `/api/v1/reports/**`、`/achievements`；
 * tasks.md T242~T255。运行需 E2E_GROUP=m7（提供历史报告夹具）。
 *
 * 执行示例：
 *   $env:E2E_ENABLED="1"; $env:E2E_GROUP="m7"; $env:E2E_ALLOW_DESTRUCTIVE="1"
 *   npx playwright test e2e/m7-reports.spec.ts
 */

test.skip(
  !E2E_ENABLED,
  'M7 E2E 需真实全栈环境（MySQL/Redis/RocketMQ/Nacos + gateway/data/ai/curriculum + 前端）；设置 E2E_ENABLED=1 后执行'
)
test.use({ baseURL: BASE_URL })

interface RatioCard {
  percent: number | null
  numerator: number
  denominator: number
}

interface KeyConclusion {
  conclusion: string
  supportMetric: string
  jumpRef: string
}

interface AnnualStatsResponse {
  year: number
  suggestionExecution: RatioCard
  courseUpdateCompletion: RatioCard
  practiceProject: {
    yearlyCompleted: number | null
    cumulative: number | null
    resourceCompletenessPercent: number | null
  }
  conclusions: KeyConclusion[]
}

interface ThreeYearResponse {
  startYear: number
  endYear: number
  years: Array<{
    year: number
    updatedCourseCount: number | null
    newPracticeProjectCount: number | null
    skillPointCoveragePercent: number | null
  }>
  totals: {
    updatedCourseCount: number
    newPracticeProjectCount: number
    skillPointCoveragePercent: number | null
  }
}

interface AchievementResponse {
  category: string
  categoryLabel: string
  achievementName: string
}

interface ReportPageResponse {
  records: Array<{ reportCode: string; reportName: string; statusLabel: string }>
  total: number
}

const percentText = (value: number | null): string =>
  value === null ? '无数据' : `${value.toFixed(1)}%`

test.beforeEach(async ({ page }) => {
  await login(page, ADMIN.account, ADMIN.password)
})

test('AC-60 should show annual report card, report library and online reading', async ({ page }) => {
  await page.goto('/reports')
  await expect(page.getByTestId('reports-view')).toBeVisible()
  await expect(page.getByTestId('annual-report-card')).toBeVisible()
  await expect(page.getByTestId('report-library')).toBeVisible()

  const items = page.getByTestId('report-item')
  expect(await items.count()).toBeGreaterThan(0)
  await expect(items.first().getByTestId('report-status')).toHaveText(/已发布|评审中|已存档/)

  await page.getByTestId('hero-read').click()
  await expect(page.getByTestId('report-detail')).toBeVisible()
  await expect(page.getByTestId('report-cover')).toBeVisible()
  expect(await page.getByTestId('detail-catalog').count()).toBeGreaterThanOrEqual(1)
  await expect(page.getByTestId('detail-summary')).toBeVisible()
  await expect(page.getByTestId('detail-metric-card')).toHaveCount(4)
})

test('AC-61 should show annual stats and key conclusions consistent with API', async ({ page }) => {
  const year = new Date().getFullYear()
  const stats = await apiGet<AnnualStatsResponse>(page, `/api/v1/reports/annual-stats?year=${year}`)
  const reports = await apiGet<ReportPageResponse>(page, '/api/v1/reports')

  await page.goto('/reports')
  await expect(page.getByTestId('annual-stats')).toBeVisible()
  await expect(page.getByTestId('annual-report-count')).toHaveText(String(reports.total))
  await expect(page.getByTestId('annual-suggestion-rate')).toHaveText(
    percentText(stats.suggestionExecution.percent)
  )
  await expect(page.getByTestId('annual-course-rate')).toHaveText(
    percentText(stats.courseUpdateCompletion.percent)
  )
  await expect(page.getByTestId('annual-practice')).toHaveText(
    stats.practiceProject.yearlyCompleted === null
      ? '无数据'
      : String(stats.practiceProject.yearlyCompleted)
  )

  const conclusions = page.getByTestId('annual-conclusion')
  await expect(conclusions).toHaveCount(stats.conclusions.length)
  if (stats.conclusions.length === 0) {
    await expect(page.getByTestId('annual-conclusion-empty')).toBeVisible()
    return
  }

  // 每条结论含支撑指标，并可跳转到对应分析依据。
  await expect(conclusions.first()).toContainText(stats.conclusions[0].supportMetric)
  await page.getByTestId('annual-conclusion-link').first().click()
  await expect
    .poll(() => new URL(page.url()).pathname)
    .toBe(stats.conclusions[0].jumpRef.split('?')[0])
})

test('AC-62 should show three-year effectiveness matching API years and totals', async ({ page }) => {
  const threeYear = await apiGet<ThreeYearResponse>(page, '/api/v1/reports/three-year')

  await page.goto('/reports')
  await expect(page.getByTestId('three-year')).toBeVisible()
  await expect(page.getByTestId('three-year-row')).toHaveCount(threeYear.years.length)
  await expect(page.getByTestId('three-year-total')).toContainText(
    `${threeYear.totals.updatedCourseCount} 门`
  )
  await expect(page.getByTestId('three-year-total')).toContainText(
    `${threeYear.totals.newPracticeProjectCount} 个`
  )
  await expect(page.getByTestId('three-year-total')).toContainText(
    percentText(threeYear.totals.skillPointCoveragePercent)
  )
})

test('AC-64 should show achievement ledger with five categories and disabled export', async ({ page }) => {
  const year = new Date().getFullYear()
  const achievements = await apiGet<AchievementResponse[]>(
    page,
    `/api/v1/achievements?year=${year}`
  )

  await page.goto('/reports')
  await expect(page.getByTestId('achievement-ledger')).toBeVisible()
  await expect(page.getByTestId('achievement-row')).toHaveCount(achievements.length)

  const labels = [...new Set(achievements.map((item) => item.categoryLabel))]
  expect(labels.length).toBeGreaterThanOrEqual(1)
  for (const label of labels) {
    await expect(page.getByTestId('achievement-ledger')).toContainText(label)
  }

  // 本期不实现导出台账：入口必须置灰（C-18）。
  const exportButton = page.getByTestId('achievement-ledger').getByRole('button', {
    name: '导出成果台账'
  })
  await expect(exportButton).toBeDisabled()

  await page.getByTestId('achievement-ledger').getByRole('button', { name: '查看年度建议' }).click()
  await expect.poll(() => new URL(page.url()).pathname).toBe('/suggestions')
})

test('AC-32 should compose an analysis report from template', async ({ page, browser }) => {
  const analystAccount = `e2e_m7_ac32_${RUN_ID}`
  const reportName = `E2E-AC32-报告编制-${RUN_ID}`

  await createTempAccount(page, {
    name: 'E2E-M7 数据分析员',
    accountName: analystAccount,
    roleCode: 'DATA_ANALYST',
    city: '南京'
  })

  const analyst = await newLoggedInPage(browser, analystAccount, TEMP_PASSWORD)
  try {
    await analyst.page.goto('/reports')
    await expect(analyst.page.getByTestId('report-compose')).toBeVisible()

    await analyst.page.getByTestId('compose-report-name').fill(reportName)
    await analyst.page.getByTestId('compose-template').selectOption('QUARTER_ANALYSIS')
    await analyst.page.getByTestId('compose-cover-period').fill('2026 Q3')
    await analyst.page.getByTestId('compose-page-count').fill('6')
    await analyst.page.getByTestId('compose-summary').fill('E2E AC-32 报告编制')

    const created = analyst.page.waitForResponse(
      (response) =>
        response.url().endsWith('/api/v1/reports') &&
        response.request().method() === 'POST'
    )
    await analyst.page.getByTestId('compose-submit').click()
    expect((await created).ok()).toBeTruthy()

    await expect(
      analyst.page.getByTestId('report-item').filter({ hasText: reportName })
    ).toBeVisible()
  } finally {
    await analyst.close()
  }
})
