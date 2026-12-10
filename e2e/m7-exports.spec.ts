import fs from 'node:fs'
import { expect, test, type Download } from '@playwright/test'
import { ADMIN, BASE_URL, E2E_ENABLED, login } from './support/m7-helpers'

/**
 * M7 导出（AC-89/90/91）：年度/分析报告 PDF+Excel、看板统计报告 Excel、建议报告 PDF+Excel；
 * 只读角色可导出但无采纳/修改入口；Word 不提供。
 *
 * 依据：spec.md REQ-73、AC-89/90/91；plan.md#3.2 `/reports/{id}/export`、`/dashboard/export`、
 * `/suggestions/export`；tasks.md T266~T273。
 */

test.skip(
  !E2E_ENABLED,
  'M7 E2E 需真实全栈环境（MySQL/Redis/RocketMQ/Nacos + gateway/data/ai/curriculum + 前端）；设置 E2E_ENABLED=1 后执行'
)
test.use({ baseURL: BASE_URL })

async function downloadSize(download: Download): Promise<number> {
  const filePath = await download.path()
  expect(filePath, '下载文件应落盘可读取').toBeTruthy()
  return fs.statSync(filePath as string).size
}

test.beforeEach(async ({ page }) => {
  await login(page, ADMIN.account, ADMIN.password)
})

test('AC-89 should export annual report as PDF and Excel without Word entry', async ({ page }) => {
  await page.goto('/reports')
  await expect(page.getByTestId('annual-report-card')).toBeVisible()

  const heroDownload = page.waitForEvent('download')
  await page.getByTestId('hero-download').click()
  const pdf = await heroDownload
  expect(pdf.suggestedFilename()).toMatch(/^RPT-.*\.pdf$/)
  expect(await downloadSize(pdf)).toBeGreaterThan(0)

  await page.getByTestId('hero-read').click()
  const detail = page.getByTestId('report-detail')
  await expect(detail).toBeVisible()
  await expect(detail.getByText('Word')).toHaveCount(0)

  const excelDownload = page.waitForEvent('download')
  await detail.getByTestId('export-excel').click()
  const excel = await excelDownload
  expect(excel.suggestedFilename()).toMatch(/\.xlsx$/)
  expect(await downloadSize(excel)).toBeGreaterThan(0)

  const pdfDownload = page.waitForEvent('download')
  await detail.getByTestId('export-pdf').click()
  const detailPdf = await pdfDownload
  expect(detailPdf.suggestedFilename()).toMatch(/\.pdf$/)
  expect(await downloadSize(detailPdf)).toBeGreaterThan(0)
})

test('AC-90 should export dashboard statistics under current filters', async ({ page }) => {
  await page.goto('/dashboard')
  const exportButton = page.getByTestId('dashboard-export-excel')
  await expect(exportButton).toBeVisible()

  const downloadPromise = page.waitForEvent('download')
  await exportButton.click()
  const download = await downloadPromise
  expect(download.suggestedFilename()).toMatch(/^dashboard-.*\.xlsx$/)
  expect(await downloadSize(download)).toBeGreaterThan(0)
  await expect(page.getByTestId('dashboard-export-error')).toHaveCount(0)
})

test('AC-91 should export suggestions and hide adopt actions for read-only role', async ({ page }) => {
  await page.goto('/suggestions')
  await expect(page.getByTestId('suggestion-page-header')).toBeVisible()
  const exportActions = page.getByTestId('export-actions').first()
  await expect(exportActions).toBeVisible()

  // 系统管理员无「建议审阅确认」权限点：可导出，但不出现采纳入口。
  await expect(page.getByTestId('adopt-suggestion')).toHaveCount(0)

  const pdfDownload = page.waitForEvent('download')
  await exportActions.getByTestId('export-pdf').click()
  const pdf = await pdfDownload
  expect(pdf.suggestedFilename()).toMatch(/^suggestions\.pdf$/)
  expect(await downloadSize(pdf)).toBeGreaterThan(0)

  const excelDownload = page.waitForEvent('download')
  await exportActions.getByTestId('export-excel').click()
  const excel = await excelDownload
  expect(excel.suggestedFilename()).toMatch(/^suggestions\.xlsx$/)
  expect(await downloadSize(excel)).toBeGreaterThan(0)
})
