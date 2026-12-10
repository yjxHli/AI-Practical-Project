import { expect, test, type Page } from '@playwright/test'

/**
 * M5 课程服务端到端冒烟（T204/T321）：新建课程体系 → 维护课程 → 技能点关联 → 概览覆盖率核对
 * → 同步产业技能标签 → 更新提示展示 → 大纲预览/导出 → 生成更新建议。
 *
 * 运行前置（缺一不可）：
 * 1. MySQL（curriculum_db/user_db/data_db）、Redis、RocketMQ(name-server) 可用；
 * 2. gateway-service(8080) / user-service(8081) / data-service(8083) / curriculum-service(8084) 已启动；
 * 3. 前端 dev/preview 已启动（默认 http://localhost:5173）；
 * 4. 数据分析员或教师账号（E2E_ACCOUNT/E2E_PASSWORD，需可访问 /courses）；
 * 5. data_db 存在至少两个岗位侧技能标签（建议 fixture：E2ECovered/E2EGrow，本期/上期频次 >0），
 *    否则同步与更新提示为空，AC-53/54 断言不成立。
 *
 * 执行：
 *   $env:E2E_ENABLED="1"; $env:E2E_BASE_URL="http://localhost:5173"
 *   $env:E2E_ACCOUNT="<账号>"; $env:E2E_PASSWORD="<密码>"
 *   npx playwright test e2e/m5-courses.spec.ts
 *
 * 注意：未设置 E2E_ENABLED=1 时全部用例显式跳过；跳过不等于通过。
 * 依据：tasks.md#T204/T321；plan.md#6.1 M5；spec.md REQ-16~18/52~54、AC-21~23/52~54、ASM-16、OPEN-07。
 */

const E2E_ENABLED = process.env.E2E_ENABLED === '1'
const ACCOUNT = process.env.E2E_ACCOUNT
const PASSWORD = process.env.E2E_PASSWORD

test.skip(
  !E2E_ENABLED,
  'M5 E2E 需真实全栈环境（MySQL/Redis/RocketMQ + 服务 + 前端）；设置 E2E_ENABLED=1 后执行'
)
test.skip(
  E2E_ENABLED && (!ACCOUNT || !PASSWORD),
  'M5 E2E 需可访问 /courses 的账号：设置 E2E_ACCOUNT / E2E_PASSWORD'
)

test.use({ baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:5173' })

async function login(page: Page): Promise<void> {
  await page.goto('/login')
  await page.getByTestId('account').fill(ACCOUNT as string)
  await page.getByTestId('password').fill(PASSWORD as string)
  await page.locator('form button[type="submit"]').click()
  await page.waitForURL((url) => !url.pathname.startsWith('/login'))
}

test('M5-01 课程体系→课程→技能点关联→概览→同步标签→更新提示（AC-21/22/23/52/53/54）', async ({
  page
}) => {
  test.slow()
  await login(page)
  await page.goto('/courses')
  await expect(page.getByTestId('courses-system-select')).toBeVisible()

  // AC-53 同步产业技能标签：课程侧副本生效（标签候选在选中课程后可见）
  await page.getByTestId('courses-sync-tags').click()

  // AC-21 新建课程体系（专业/学年/版本必填，创建后切换为当前体系）
  const stamp = Date.now()
  await page.getByTestId('courses-create-system-toggle').click()
  await page.getByTestId('system-major-name').fill(`E2E软件工程-${stamp}`)
  await page.getByTestId('system-academic-year').fill('2026-2027')
  await page.getByTestId('system-version-no').fill('E2E-V1')
  await page.getByTestId('system-submit').click()
  await expect(page.getByTestId('courses-system-select')).toContainText('E2E-V1')

  // AC-22 在体系下新建课程（含大纲教学单元），目录分组可见
  await page.getByTestId('course-create-toggle').click()
  await expect(page.getByTestId('course-form')).toBeVisible()
  await page.getByTestId('course-name').fill('E2E 数据结构')
  await page.getByTestId('course-code').fill(`E2E-CS-${stamp}`)
  await page.getByTestId('syllabus-add-unit').click()
  await page.getByTestId('syllabus-unit-name-0').fill('线性表')
  await page.getByTestId('syllabus-unit-hours-0').fill('8')
  await page.getByTestId('course-submit').click()
  await expect(page.getByTestId('courses-group-CORE')).toContainText('E2E 数据结构')

  // AC-23 新建知识技能点并关联产业技能标签（保存即入知识图谱）
  await page.locator('[data-testid^="course-item-"]').filter({ hasText: 'E2E 数据结构' }).click()
  await page.getByTestId('skill-point-create-toggle').click()
  await expect(page.getByTestId('skill-point-modal')).toBeVisible()
  // 同步列表同时包含 STD 与 INDUSTRY 标签；覆盖率只统计产业标签，显式选择 E2ECovered。
  const coveredTagOption = page
    .getByTestId('skill-point-tags')
    .locator('label')
    .filter({ hasText: 'E2ECovered' })
    .locator('input[type="checkbox"]')
  await expect(coveredTagOption).toBeVisible({ timeout: 30_000 })
  const skillCode = `E2E-SP-${stamp}`
  await page.getByTestId('skill-point-code').fill(skillCode)
  await page.getByTestId('skill-point-name').fill('掌握线性表')
  await page.getByTestId('skill-point-bloom').selectOption('APPLY')
  await coveredTagOption.check()
  await page.getByTestId('skill-point-submit').click()
  await expect(page.getByTestId('skill-point-list')).toContainText(skillCode)

  // AC-52 概览指标与知识图谱覆盖率（覆盖 1/2 产业标签 = 50.0%，OPEN-07 口径）
  await page.getByTestId('courses-sync-tags').click()
  // 更新提示 GET 仅读取持久化结果；通过页面可见的“重建更新提示”入口重建后刷新数据。
  await page.getByTestId('courses-rebuild-prompts').click()
  await expect(page.getByTestId('update-prompts')).toBeVisible()
  await expect(page.getByTestId('overview-course-total')).toHaveText('1')
  await expect(page.getByTestId('overview-skill-points')).toHaveText('1')
  await expect(page.getByTestId('overview-coverage')).toContainText('50.0%')

  // AC-54 更新提示：逐条展示增长率/覆盖情况/建议，并标记待更新与高优先级
  const prompts = page.locator('[data-testid^="prompt-item-"]')
  await expect(prompts.first()).toBeVisible({ timeout: 30_000 })
  await expect(prompts.first()).toContainText(
    /优先新增|建议增补|课程补强|基本匹配|覆盖充分|维持现状/
  )
  const coveredPrompt = prompts.filter({ hasText: 'E2ECovered' })
  await expect(coveredPrompt).toContainText('课程补强')
  await expect(coveredPrompt.getByTestId('prompt-high')).toBeVisible()
  await expect(coveredPrompt.getByTestId('prompt-pending')).toBeVisible()

  // AC-22 课程大纲预览与导出（右上角预览弹窗 + 单课程 PDF/Excel + 整体系 PDF）
  await page.getByTestId('system-syllabus-preview').click()
  const preview = page.getByTestId('syllabus-preview-modal')
  await expect(preview).toBeVisible()
  await expect(preview).toContainText('线性表')
  await page.getByTestId('syllabus-preview-close').click()

  const coursePdf = page.waitForEvent('download')
  await page.getByTestId('course-syllabus-export-pdf').click()
  expect((await coursePdf).suggestedFilename()).toMatch(/\.pdf$/)

  const courseExcel = page.waitForEvent('download')
  await page.getByTestId('course-syllabus-export-excel').click()
  expect((await courseExcel).suggestedFilename()).toMatch(/\.xlsx$/)

  const systemPdf = page.waitForEvent('download')
  await page.getByTestId('system-syllabus-export-pdf').click()
  expect((await systemPdf).suggestedFilename()).toMatch(/\.pdf$/)

  // AC-54 生成更新建议：按已存提示生成课程内容类建议并回显 ADJ 编号
  await coveredPrompt.locator('[data-testid^="prompt-to-suggestion-"]').click()
  await expect(coveredPrompt).toContainText(/ADJ-\d{8}-\d{3}/)
})
