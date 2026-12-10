import { expect, test, type Page } from '@playwright/test'
import {
  ADMIN,
  BASE_URL,
  E2E_ENABLED,
  RUN_ID,
  SUPERADMIN,
  TEMP_PASSWORD,
  apiGet,
  createTempAccount,
  login,
  newLoggedInPage
} from './support/m7-helpers'

/**
 * M7 报告评审（AC-63）：调整窗口未完成时拒绝编制年度/建议类报告；
 * 报告创建后四级评审可通过/驳回、驳回必填意见、外部专家阶段需先录意见、最终阶段发布；
 * 历史报告无评审进度时可“发起评审”补写四级进度。
 *
 * 依据：spec.md AC-63、REQ-26/REQ-61；plan.md#3.2 `/reports/{id}/review*`；
 * tasks.md T250/T251、T372~T376。运行需 E2E_GROUP=m7。
 */

test.skip(
  !E2E_ENABLED,
  'M7 E2E 需真实全栈环境（MySQL/Redis/RocketMQ/Nacos + gateway/data/ai/curriculum + 前端）；设置 E2E_ENABLED=1 后执行'
)
test.use({ baseURL: BASE_URL })

const HISTORICAL_REPORT_NAME = 'E2E-AC63-历史报告（无评审进度）'

async function waitReviewResponse(page: Page): Promise<void> {
  await page.waitForResponse(
    (response) =>
      /\/api\/v1\/reports\/\d+\/review$/.test(new URL(response.url()).pathname) &&
      response.request().method() === 'POST'
  )
}

async function openReportForReview(page: Page, reportName: string): Promise<void> {
  await page.goto('/reports')
  await expect(page.getByTestId('reports-view')).toBeVisible()
  const item = page.getByTestId('report-item').filter({ hasText: reportName })
  await expect(item).toBeVisible()
  await item.getByTestId('report-open').click()
  await expect(page.getByTestId('report-detail')).toBeVisible()
  // 关闭在线阅读弹层，回到评审区（关闭按钮为弹层头部首个 button）。
  await page.getByTestId('report-detail').locator('button').first().click()
  await expect(page.getByTestId('report-detail')).toBeHidden()
}

test.beforeEach(async ({ page }) => {
  await login(page, ADMIN.account, ADMIN.password)
})

test('AC-63 should reject annual report when adjustment review is incomplete', async ({
  page,
  browser
}) => {
  const analystAccount = `e2e_m7_gate_${RUN_ID}`
  await createTempAccount(page, {
    name: 'E2E-M7 数据分析员',
    accountName: analystAccount,
    roleCode: 'DATA_ANALYST',
    city: '南京'
  })

  const analyst = await newLoggedInPage(browser, analystAccount, TEMP_PASSWORD)
  try {
    const window = await apiGet<{ currentStage: string }>(
      analyst.page,
      '/api/v1/suggestions/adjustment-window'
    )
    if (window.currentStage === '评审完成') {
      test.info().annotations.push({
        type: 'skip-branch',
        description: '调整窗口四级评审已完成，年度/建议类报告前置拒绝分支不适用'
      })
      return
    }

    await analyst.page.goto('/reports')
    await expect(analyst.page.getByTestId('report-compose')).toBeVisible()
    await analyst.page.getByTestId('compose-report-name').fill(`E2E-AC63-年度报告-${RUN_ID}`)
    await analyst.page.getByTestId('compose-template').selectOption('ANNUAL')
    await analyst.page.getByTestId('compose-submit').click()
    await expect(analyst.page.getByTestId('compose-server-error')).toContainText(
      '尚未完成四级评审'
    )
  } finally {
    await analyst.close()
  }
})

test('AC-63 should run four-stage review, require expert opinion and publish report', async ({
  page,
  browser
}) => {
  test.slow()
  const analystAccount = `e2e_m7_review_${RUN_ID}`
  const reportName = `E2E-AC63-评审报告-${RUN_ID}`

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
    await analyst.page.getByTestId('compose-page-count').fill('8')
    await analyst.page.getByTestId('compose-summary').fill('E2E AC-63 四级评审')

    const created = analyst.page.waitForResponse(
      (response) =>
        response.url().endsWith('/api/v1/reports') &&
        response.request().method() === 'POST'
    )
    await analyst.page.getByTestId('compose-submit').click()
    expect((await created).ok()).toBeTruthy()
  } finally {
    await analyst.close()
  }

  const reviewer = await newLoggedInPage(browser, SUPERADMIN.account, SUPERADMIN.password)
  try {
    await openReportForReview(reviewer.page, reportName)
    const stages = reviewer.page.getByTestId('review-stage')
    await expect(stages).toHaveCount(4)
    await expect(stages.nth(0)).toContainText('进行中')

    // 驳回未填意见：显式拒绝，不提交。
    await reviewer.page.getByTestId('report-review-reject').click()
    await expect(reviewer.page.getByTestId('report-review-modal')).toBeVisible()
    await reviewer.page.getByTestId('report-review-submit').click()
    await expect(reviewer.page.getByTestId('report-review-error')).toContainText(
      '驳回须填写评审意见'
    )
    await reviewer.page
      .getByTestId('report-review-opinion-input')
      .fill('E2E 驳回原因：补充区域对比数据')
    await Promise.all([
      waitReviewResponse(reviewer.page),
      reviewer.page.getByTestId('report-review-submit').click()
    ])
    await expect(stages.nth(0)).toContainText('已驳回')

    // 院内初审通过 → 校领导审阅。
    await reviewer.page.getByTestId('report-review-approve').click()
    await Promise.all([
      waitReviewResponse(reviewer.page),
      reviewer.page.getByTestId('report-review-submit').click()
    ])
    await expect(stages.nth(0)).toContainText('已通过')
    await expect(stages.nth(1)).toContainText('进行中')

    // 校领导审阅通过 → 外部专家评审。
    await reviewer.page.getByTestId('report-review-approve').click()
    await Promise.all([
      waitReviewResponse(reviewer.page),
      reviewer.page.getByTestId('report-review-submit').click()
    ])
    await expect(stages.nth(1)).toContainText('已通过')
    await expect(stages.nth(2)).toContainText('进行中')

    // 外部专家阶段无意见不得通过。
    await reviewer.page.getByTestId('report-review-approve').click()
    await reviewer.page.getByTestId('report-review-submit').click()
    await expect(reviewer.page.getByTestId('report-review-error')).toContainText(
      '至少录入一条评审意见'
    )
    await reviewer.page.getByTestId('report-review-cancel').click()

    await reviewer.page.getByTestId('opinion-expert').fill('E2E 外审专家')
    await reviewer.page.getByTestId('opinion-text').fill('E2E 外部专家意见：结构完整，建议补充区域对比')
    await reviewer.page.getByTestId('opinion-submit').click()
    await expect(reviewer.page.getByTestId('review-opinion').last()).toContainText(
      'E2E 外部专家意见'
    )

    // 外部专家评审通过 → 成果发布与归档。
    await reviewer.page.getByTestId('report-review-approve').click()
    await Promise.all([
      waitReviewResponse(reviewer.page),
      reviewer.page.getByTestId('report-review-submit').click()
    ])
    await expect(stages.nth(2)).toContainText('已通过')
    await expect(stages.nth(3)).toContainText('进行中')

    // 最终阶段通过 → 报告已发布。
    await reviewer.page.getByTestId('report-review-approve').click()
    await Promise.all([
      waitReviewResponse(reviewer.page),
      reviewer.page.getByTestId('report-review-submit').click()
    ])
    const item = reviewer.page.getByTestId('report-item').filter({ hasText: reportName })
    await expect(item.getByTestId('report-status')).toHaveText('已发布')
  } finally {
    await reviewer.close()
  }
})

test('AC-63 should initiate review for historical report without progress', async ({
  page,
  browser
}) => {
  const reviewer = await newLoggedInPage(browser, SUPERADMIN.account, SUPERADMIN.password)
  try {
    await reviewer.page.goto('/reports')
    await expect(reviewer.page.getByTestId('reports-view')).toBeVisible()
    const item = reviewer.page
      .getByTestId('report-item')
      .filter({ hasText: HISTORICAL_REPORT_NAME })
    if ((await item.count()) === 0) {
      test.skip(true, '未找到 m7 历史报告夹具：请以 E2E_GROUP=m7 且允许破坏性夹具运行')
    }

    await item.getByTestId('report-open').click()
    await expect(reviewer.page.getByTestId('report-detail')).toBeVisible()
    await reviewer.page.getByTestId('report-detail').locator('button').first().click()
    await expect(reviewer.page.getByTestId('report-detail')).toBeHidden()

    await expect(reviewer.page.getByTestId('review-empty')).toBeVisible()
    const initiated = reviewer.page.waitForResponse(
      (response) =>
        /\/api\/v1\/reports\/\d+\/review\/initiate$/.test(
          new URL(response.url()).pathname
        ) && response.request().method() === 'POST'
    )
    await reviewer.page.getByTestId('report-review-initiate').click()
    expect((await initiated).ok()).toBeTruthy()
    await expect(reviewer.page.getByTestId('review-stage')).toHaveCount(4)
    await expect(reviewer.page.getByTestId('review-stage').first()).toContainText('进行中')
  } finally {
    await reviewer.close()
  }
})
