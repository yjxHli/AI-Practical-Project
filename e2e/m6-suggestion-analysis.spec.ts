import { expect, test, type Page } from '@playwright/test'

/**
 * M6 专业调整建议 + 岗位与技能分析端到端冒烟（T241）：
 * 生成预估 → 异步生成 → 清单 → 查看依据 → 采纳（仅改状态）→ 洞察转建议
 * → 分析页四 Tab 与下钻 → 需求预测 → 导出与引擎信息 → 调整窗口与影响评估。
 *
 * 运行前置（缺一不可）：
 * 1. MySQL（data_db/user_db/ai_db/curriculum_db）、Redis、RocketMQ(name-server) 可用；
 * 2. gateway(8080) / user-service(8081) / ai-service(8082) / data-service(8083) /
 *    curriculum-service(8084) 已启动；
 * 3. 前端 dev/preview 已启动（默认 http://localhost:5173）；
 * 4. 专业负责人账号（E2E_ACCOUNT/E2E_PASSWORD，具备“建议审阅确认”权限点）；
 * 5. data_db 存在可分析的有效岗位数据与至少一条未确认建议，且已配置调整窗口，
 *    关联洞察可生成（技能-岗位数据非空），否则 AC-45/49/50 断言不成立。
 *
 * 执行：
 *   $env:E2E_ENABLED="1"; $env:E2E_BASE_URL="http://localhost:5173"
 *   $env:E2E_ACCOUNT="<账号>"; $env:E2E_PASSWORD="<密码>"
 *   npx playwright test e2e/m6-suggestion-analysis.spec.ts
 *
 * 注意：未设置 E2E_ENABLED=1 时全部用例显式跳过；跳过不等于通过。
 * 依据：tasks.md#T241；plan.md#6.1 M6；spec.md AC-24~26/40~50/98、INV-05、UH-12/15。
 */

const E2E_ENABLED = process.env.E2E_ENABLED === '1'
const ACCOUNT = process.env.E2E_ACCOUNT
const PASSWORD = process.env.E2E_PASSWORD

test.skip(
  !E2E_ENABLED,
  'M6 E2E 需真实全栈环境（MySQL/Redis/RocketMQ + 服务 + 前端）；设置 E2E_ENABLED=1 后执行'
)
test.skip(
  E2E_ENABLED && (!ACCOUNT || !PASSWORD),
  'M6 E2E 需专业负责人账号：设置 E2E_ACCOUNT / E2E_PASSWORD'
)

test.use({ baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:5173' })

async function login(page: Page): Promise<void> {
  await page.goto('/login')
  await page.getByTestId('account').fill(ACCOUNT as string)
  await page.getByTestId('password').fill(PASSWORD as string)
  await page.locator('form button[type="submit"]').click()
  await page.waitForURL((url) => !url.pathname.startsWith('/login'))
}

test('M6-01 生成建议→查看依据→采纳仅改状态（AC-24/25/26/47/48）', async ({ page }) => {
  test.slow()
  await login(page)
  await page.goto('/suggestions')
  await expect(page.getByTestId('suggestion-page-header')).toBeVisible()
  await page.getByTestId('wizard-open').click()
  await expect(page.getByTestId('wizard-modal')).toBeVisible()

  // AC-24 生成前预估：目标体系/依据周期/范围/补充说明 → 预计条数/耗时/样本量
  const yearSelect = page.getByTestId('wizard-system-year')
  await expect(yearSelect.locator('option')).not.toHaveCount(0)
  await yearSelect.selectOption({ index: 0 })
  await page.getByTestId('wizard-system-version').selectOption({ index: 0 })
  await page.getByTestId('wizard-period').selectOption({ index: 0 })
  await page.getByTestId('wizard-remark').fill('M6 E2E 冒烟')
  await expect(page.getByTestId('wizard-estimate')).toContainText('预计')

  // AC-24 异步生成并等待完成
  await page.getByTestId('wizard-generate').click()
  await expect(page.getByTestId('task-progress')).toContainText('COMPLETED', { timeout: 120_000 })
  await expect(page.getByTestId('stats-total')).not.toHaveText('—')
  // 生成完成后弹窗保留进度信息，需显式关闭后再操作背后的清单。
  await page.getByTestId('wizard-close').click()
  await expect(page.getByTestId('wizard-modal')).toHaveCount(0)

  // AC-47 类型 Tab 筛选仅展示对应类型
  await page.getByTestId('tab-SKILL_POINT').click()
  await expect(page.locator('[data-testid="suggestion-item"]').first()).toBeVisible()

  // AC-25/AC-48 每条含编号/类型/状态；查看依据展示依据说明与数据依据
  const firstItem = page.locator('[data-testid="suggestion-item"]').first()
  await expect(firstItem).toContainText(/建议编号\s*ADJ-\d+-\d+/)
  await expect(firstItem).toContainText('待确认')
  await firstItem.getByTestId('view-evidence').click()
  await expect(page.getByTestId('suggestion-evidence')).toBeVisible()
  await expect(page.getByTestId('evidence-description')).toBeVisible()

  // AC-48 跳转岗位与技能分析查看完整分析依据
  await page.getByTestId('evidence-analysis-link').click()
  await expect(page).toHaveURL(/\/analysis$/)
  await page.goBack()

  // AC-26 采纳仅改状态（INV-05）：状态变为已确认，不跳转课程维护
  await page.getByTestId('tab-ALL').click()
  const pendingItem = page
    .locator('[data-testid="suggestion-item"]')
    .filter({ has: page.getByTestId('adopt-suggestion') })
    .first()
  await expect(pendingItem).toContainText('待确认')
  // 采纳后该条不再含采纳按钮，原 locator 会命中下一条待确认项；按编号定位同一张卡片再断言状态。
  const adjNo = (await pendingItem.innerText()).match(/ADJ-\d+-\d+/)?.[0]
  expect(adjNo).toBeTruthy()
  await pendingItem.getByTestId('adopt-suggestion').click()
  await expect(
    page.locator('[data-testid="suggestion-item"]').filter({ hasText: adjNo as string })
  ).toContainText('已确认')
  await expect(page).toHaveURL(/\/suggestions$/)
})

test('M6-02 分析页四 Tab→洞察转建议→预测→导出与引擎信息（AC-40~46/98）', async ({ page }) => {
  test.slow()
  await login(page)

  // AC-40 看板入口带参落位
  await page.goto('/analysis?periodType=QUARTER&periodValue=2026Q3&region=江苏省')
  await expect(page.getByTestId('analysis-kpi')).toBeVisible()
  await expect(page.getByTestId('analysis-disclaimer')).toContainText('仅供专业建设参考')

  // AC-41 4 张 KPI 卡（当前口径：岗位需求/岗位类别/平均招聘周期/人才供需比）
  await expect(page.getByTestId('kpi-job-demand')).toBeVisible()
  await expect(page.getByTestId('kpi-job-category')).toBeVisible()
  await expect(page.getByTestId('kpi-recruit-cycle')).toBeVisible()
  await expect(page.getByTestId('kpi-supply-demand')).toBeVisible()

  // AC-42 岗位需求结构：紧缺阈值筛选与岗位下钻
  await expect(page.getByTestId('job-structure-row-0')).toBeVisible()
  const threshold = page.getByTestId('analysis-scarcity-threshold')
  await threshold.fill('40')
  await threshold.blur()
  await expect(page.locator('[data-testid^="job-structure-row-"]').first()).toBeVisible()

  // AC-43 技能热度趋势
  await page.getByTestId('tab-skill-trend').click()
  await expect(page.getByTestId('skill-trend-panel')).toBeVisible()

  // AC-44/45 技能-岗位关联与洞察转建议
  await page.getByTestId('tab-skill-job').click()
  await expect(page.getByTestId('matrix-panel')).toBeVisible()
  await page.getByTestId('insight-to-suggestion').first().click()
  await expect(page.getByTestId('insight-success')).toContainText('ADJ-')

  // AC-98 需求预测 Tab：预测值/趋势/增长提示/MAPE/模型版本/生成时间
  await page.getByTestId('tab-prediction').click()
  await expect(page.getByTestId('prediction-panel')).toBeVisible()

  // AC-46 导出（引擎信息块已按 spec v2.33 移除，不在页面展示）
  const downloadPromise = page.waitForEvent('download')
  await page.getByTestId('export-JOB_DETAILS').click()
  const download = await downloadPromise
  expect(download.suggestedFilename()).toContain('analysis-JOB_DETAILS')
})

test('M6-03 调整窗口与评审进度、影响评估与查看汇总（AC-49/50）', async ({ page }) => {
  test.slow()
  await login(page)
  await page.goto('/suggestions')

  // AC-49 窗口起止、当前阶段与各级评审状态/负责人/待确认数
  await expect(page.getByTestId('window-name')).toBeVisible()
  await expect(page.getByTestId('window-period')).toBeVisible()
  await expect(page.getByTestId('window-current-stage')).toContainText('当前阶段')
  await expect(page.getByTestId('review-stage').first()).toBeVisible()

  // AC-50 影响课程/资源/对齐度；学生/教师无数据来源时显式“无数据”
  await expect(page.getByTestId('impact-course-count')).toBeVisible()
  await expect(page.getByTestId('impact-student-count')).toContainText('无数据')
  await expect(page.getByTestId('impact-teacher-count')).toContainText('无数据')
  await page.getByTestId('impact-summary').click()
  await expect(page).toHaveURL(/\/reports$/)
})
