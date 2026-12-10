import fs from 'node:fs'
import { expect, test, type Page } from '@playwright/test'
import {
  ADMIN,
  BASE_URL,
  E2E_ENABLED,
  RUN_ID,
  SUPERADMIN,
  apiGet,
  login,
  newLoggedInPage
} from './support/m7-helpers'

/**
 * M7 采集/质量/溯源（AC-93/94/95）与课程资源下载（AC-32）。
 * AC-93 仅做 UI 可稳定观察部分：停用任务显式跳过、不可达地址显式失败并落执行记录、可重试；
 * 定时调度自动拉取与增量判重成功入库属导入链路，已在 M2 覆盖，不在本文件重复。
 *
 * 依据：spec.md REQ-27/REQ-75/REQ-76、AC-32/93/94/95；plan.md#3.2 `/collect-tasks/**`、
 * `/quality/**`、`/data/records/{id}/traceability`；tasks.md T278~T298、T340。
 */

test.skip(
  !E2E_ENABLED,
  'M7 E2E 需真实全栈环境（MySQL/Redis/RocketMQ/Nacos + gateway/data/ai/curriculum + 前端）；设置 E2E_ENABLED=1 后执行'
)
test.use({ baseURL: BASE_URL })

interface LedgerPage {
  records: Array<{ importTaskCode: string }>
  total: number
}

interface QualityIssueVo {
  id: number
}

test.beforeEach(async ({ page }) => {
  await login(page, ADMIN.account, ADMIN.password)
})

test('AC-93 should skip disabled task and expose collect failure with retry', async ({ page }) => {
  await page.goto('/collect')
  await expect(page.getByTestId('collect-panel')).toBeVisible()

  const pausedTask = page
    .getByTestId('collect-task-row')
    .filter({ hasText: 'AI 岗位日报（暂停示例）' })
  await expect(pausedTask).toContainText('停用')
  await pausedTask.getByTestId('collect-run').click()
  await expect(page.getByTestId('collect-message')).toHaveText('任务已停用，未执行')

  const taskName = `E2E-M7-采集-${RUN_ID}`
  await page.getByTestId('collect-new').click()
  await expect(page.getByTestId('collect-form')).toBeVisible()
  await page.getByTestId('collect-name').fill(taskName)
  await page.getByTestId('collect-source').fill('E2E-M7')
  await page.getByTestId('collect-source-type').selectOption('FILE')
  await page.getByTestId('collect-target').fill('http://127.0.0.1:1/e2e-missing.csv')
  await page.getByTestId('collect-frequency').selectOption('DAILY')
  await page.getByTestId('collect-save').click()
  await expect(page.getByTestId('collect-message')).toHaveText('采集任务已保存')

  const taskRow = page.getByTestId('collect-task-row').filter({ hasText: taskName })
  await expect(taskRow).toBeVisible()

  const failedRun = page.waitForResponse(
    (response) =>
      /\/api\/v1\/collect-tasks\/\d+\/run$/.test(new URL(response.url()).pathname) &&
      response.request().method() === 'POST'
  )
  await taskRow.getByTestId('collect-run').click()
  expect((await failedRun).status()).toBeGreaterThanOrEqual(500)
  await expect(page.getByTestId('collect-message')).toContainText(/系统繁忙|失败|下载/)

  await taskRow.getByTestId('collect-executions').click()
  const executions = page.getByTestId('collect-executions-list')
  await expect(executions).toBeVisible()
  await expect(executions).toContainText('FAILED')
  await expect(executions.locator('li').first()).toContainText(/失败|白名单|非法|下载/)

  // 失败可重试：再次触发仍显式失败，并新增一条执行记录。
  const retriedRun = page.waitForResponse(
    (response) =>
      /\/api\/v1\/collect-tasks\/\d+\/run$/.test(new URL(response.url()).pathname) &&
      response.request().method() === 'POST'
  )
  await taskRow.getByTestId('collect-run').click()
  expect((await retriedRun).status()).toBeGreaterThanOrEqual(500)
  await taskRow.getByTestId('collect-executions').click()
  await expect(executions.locator('li')).toHaveCount(2)

  await taskRow.getByTestId('collect-delete').click()
  await expect(page.getByTestId('collect-message')).toHaveText('采集任务已删除')
  await expect(page.getByTestId('collect-task-row').filter({ hasText: taskName })).toHaveCount(0)
})

test('AC-94 should persist clean rule toggle and query ledger by batch', async ({ browser }) => {
  const superadmin = await newLoggedInPage(browser, SUPERADMIN.account, SUPERADMIN.password)
  try {
    const page = superadmin.page
    await page.goto('/import')
    await expect(page.getByTestId('quality-panel')).toBeVisible()

    const toggle = page.getByTestId('quality-enabled-TRIM')
    await expect(toggle).toBeVisible()
    const original = await toggle.isChecked()
    try {
      await toggle.setChecked(!original)
      await page.getByTestId('quality-save-TRIM').click()
      await expect(page.getByTestId('quality-message')).toHaveText('规则已保存')
      await page.reload()
      await expect(page.getByTestId('quality-enabled-TRIM')).toBeChecked({ checked: !original })
    } finally {
      // 无论断言结果如何都恢复原启停状态，避免影响后续导入。
      const current = page.getByTestId('quality-enabled-TRIM')
      if ((await current.isChecked()) !== original) {
        await current.setChecked(original)
        await page.getByTestId('quality-save-TRIM').click()
        await expect(page.getByTestId('quality-message')).toHaveText('规则已保存')
      }
    }

    const ledger = await apiGet<LedgerPage>(page, '/api/v1/quality/ledger?page=1&pageSize=5')
    if (ledger.total === 0) {
      test.skip(true, '质量处理台账为空，无法验证按批次查询')
    }
    const batchId = ledger.records[0].importTaskCode
    await page.getByTestId('ledger-batch-id').fill(batchId)
    await page.getByTestId('ledger-query').click()
    await expect(page.getByTestId('ledger-table')).toBeVisible()
    await expect(page.getByTestId('ledger-table')).toContainText(batchId)
  } finally {
    await superadmin.close()
  }
})

test('AC-95 should show traceability three elements or explicit 未提供', async ({ browser }) => {
  const superadmin = await newLoggedInPage(browser, SUPERADMIN.account, SUPERADMIN.password)
  try {
    const page = superadmin.page
    const issues = await apiGet<QualityIssueVo[]>(page, '/api/v1/quality/issues')
    if (issues.length === 0) {
      test.skip(true, '数据质量问题清单为空，无法定位溯源记录')
    }
    const recordId = issues[0].id

    await page.goto('/data-quality')
    await expect(page.getByTestId('data-quality-view')).toBeVisible()
    await page.getByTestId('dq-record-id').fill(String(recordId))
    await page.getByTestId('dq-locate').click()

    const trace = page.getByTestId('dq-trace')
    await expect(trace).toBeVisible()
    await expect(trace).toContainText('来源渠道')
    await expect(trace).toContainText('采集/导入时间')
    await expect(trace).toContainText('原始链接')
    await expect(trace).toContainText(/未提供|https?:\/\//)
  } finally {
    await superadmin.close()
  }
})

test('AC-32 should download course attachment for permitted role', async ({ browser }) => {
  const superadmin = await newLoggedInPage(browser, SUPERADMIN.account, SUPERADMIN.password)
  try {
    const page = superadmin.page
    const fileName = `E2E-course-attachment-${RUN_ID}.txt`
    const localFile = test.info().outputPath(fileName)
    fs.writeFileSync(localFile, 'E2E 课程资源下载验证', 'utf8')

    await page.goto('/courses')
    await expect(page.getByTestId('courses-overview')).toBeVisible()
    if ((await page.getByTestId('course-detail').count()) === 0) {
      test.skip(true, '课程目录为空，无法验证课程附件下载')
    }
    await expect(page.getByTestId('course-detail')).toBeVisible()

    const attachments = page.getByTestId('course-attachments')
    await expect(attachments).toBeVisible()
    const uploaded = page.waitForResponse(
      (response) =>
        /\/api\/v1\/courses\/\d+\/attachments$/.test(new URL(response.url()).pathname) &&
        response.request().method() === 'POST'
    )
    await page.getByTestId('course-attachment-input').setInputFiles(localFile)
    expect((await uploaded).ok()).toBeTruthy()

    const row = attachments
      .locator('[data-testid^="course-attachment-row-"]')
      .filter({ hasText: fileName })
    await expect(row).toBeVisible()

    const downloadPromise = page.waitForEvent('download')
    await row.locator('[data-testid^="course-attachment-download-"]').click()
    const download = await downloadPromise
    expect(download.suggestedFilename()).toBe(fileName)
    const filePath = await download.path()
    expect(filePath).toBeTruthy()
    expect(fs.statSync(filePath as string).size).toBeGreaterThan(0)
  } finally {
    await superadmin.close()
  }
})
