import { expect, test, type Page } from '@playwright/test'
import { ADMIN, BASE_URL, E2E_ENABLED, RUN_ID, apiGet, login } from './support/m7-helpers'

/**
 * M7 模型配置（AC-69/70/71）：新增模型进入灰度验证且 Key 不回显；主备路由策略配置与显式校验；
 * 配额用量展示与阈值配置。自动回落、100% 暂停非核心任务属后端运行时行为，不在本 E2E 内伪造。
 *
 * 依据：spec.md REQ-67~69、AC-69/70/71；plan.md#3.2 `/admin/models/**`、`route-policy`、`{id}/quota`；
 * tasks.md T256~T259、T342/T343。运行需 E2E_GROUP=m7（teardown 恢复模型路由快照）。
 */

test.skip(
  !E2E_ENABLED,
  'M7 E2E 需真实全栈环境（MySQL/Redis/RocketMQ/Nacos + gateway/data/ai/curriculum + 前端）；设置 E2E_ENABLED=1 后执行'
)
test.use({ baseURL: BASE_URL })

interface ModelVo {
  modelId: number
  modelName: string
  status: string
  statusLabel: string
}

interface QuotaVo {
  modelId: number
  quotaMonth: string
  monthlyTokenQuota: number
  usedTokens: number
  alertThresholdPct: number
  notifyMethod: string
}

async function openModelTab(page: Page): Promise<void> {
  await page.goto('/admin')
  await page.getByTestId('admin-tab-models').click()
  await expect(page.getByTestId('model-config-panel')).toBeVisible()
  await expect(page.getByTestId('model-row').first()).toBeVisible()
}

async function createModel(page: Page, name: string, apiKey: string): Promise<number> {
  await page.getByTestId('model-add-open').click()
  await expect(page.getByTestId('model-add-modal')).toBeVisible()
  await page.getByTestId('model-name-input').fill(name)
  await page.getByTestId('model-provider-input').fill('E2E 服务商')
  await page.getByTestId('model-base-url-input').fill('https://e2e.invalid/v1')
  await page.getByTestId('model-api-key-input').fill(apiKey)
  await page.getByTestId('model-remark-input').fill('E2E-M7 临时模型')

  const responsePromise = page.waitForResponse(
    (response) =>
      response.url().endsWith('/api/v1/admin/models') &&
      response.request().method() === 'POST'
  )
  await page.getByTestId('model-submit').click()
  const response = await responsePromise
  expect(response.ok()).toBeTruthy()
  const body = (await response.json()) as {
    data: ModelVo & Record<string, unknown>
  }
  await expect(page.getByTestId('model-row').filter({ hasText: name })).toBeVisible()
  return body.data.modelId
}

async function deleteModel(page: Page, modelId: number): Promise<void> {
  page.once('dialog', (dialog) => void dialog.accept())
  const responsePromise = page.waitForResponse(
    (response) =>
      new URL(response.url()).pathname.endsWith(`/api/v1/admin/models/${modelId}`) &&
      response.request().method() === 'DELETE'
  )
  await page.getByTestId(`model-delete-${modelId}`).click()
  expect((await responsePromise).ok()).toBeTruthy()
  await expect(page.getByTestId(`model-delete-${modelId}`)).toHaveCount(0)
}

test.beforeEach(async ({ page }) => {
  await login(page, ADMIN.account, ADMIN.password)
})

test('AC-69 should create model in grey validation without exposing API key', async ({ page }) => {
  const modelName = `E2E-M7-模型-${RUN_ID}`
  const apiKey = `E2E-Key-${RUN_ID}`
  await openModelTab(page)

  await page.getByTestId('model-add-open').click()
  await page.getByTestId('model-name-input').fill(modelName)
  await page.getByTestId('model-provider-input').fill('E2E 服务商')
  await page.getByTestId('model-base-url-input').fill('https://e2e.invalid/v1')
  await page.getByTestId('model-api-key-input').fill(apiKey)

  const responsePromise = page.waitForResponse(
    (response) =>
      response.url().endsWith('/api/v1/admin/models') &&
      response.request().method() === 'POST'
  )
  await page.getByTestId('model-submit').click()
  const response = await responsePromise
  expect(response.ok()).toBeTruthy()
  const bodyText = await response.text()
  expect(bodyText).not.toContain(apiKey)
  expect(bodyText).not.toContain('apiKeyCipher')

  const row = page.getByTestId('model-row').filter({ hasText: modelName })
  await expect(row).toBeVisible()
  await expect(row.getByTestId('model-status')).toHaveText('灰度验证')
  // Key 保存后立即清空且不再回显。
  await expect(page.getByTestId('model-api-key-input')).toHaveValue('')

  const models = await apiGet<ModelVo[]>(page, '/api/v1/admin/models')
  const created = models.find((model) => model.modelName === modelName)
  expect(created, '新增模型应出现在列表').toBeTruthy()
  expect(created).not.toHaveProperty('apiKey')

  await deleteModel(page, (created as ModelVo).modelId)
})

test('AC-70 should validate route policy and persist primary/backup thresholds', async ({ page }) => {
  await openModelTab(page)
  const models = await apiGet<ModelVo[]>(page, '/api/v1/admin/models')
  const primary = models.find((model) => model.status === 'ENABLED')
  expect(primary, '需存在一个已启用模型作为主模型').toBeTruthy()

  const backupName = `E2E-M7-备用模型-${RUN_ID}`
  const backupId = await createModel(page, backupName, `E2E-Backup-Key-${RUN_ID}`)

  await page.getByTestId('route-open').click()
  await expect(page.getByTestId('route-modal')).toBeVisible()

  // 主备相同：显式拒绝。
  await page.getByTestId('route-primary').selectOption(String(backupId))
  await page.getByTestId('route-backup').selectOption(String(backupId))
  await page.getByTestId('route-save').click()
  await expect(page.getByTestId('route-error')).toContainText('不能相同')

  // 合法主备 + 触发条件：保存后运行状态回显。
  await page.getByTestId('route-primary').selectOption(String((primary as ModelVo).modelId))
  await page.getByTestId('route-backup').selectOption(String(backupId))
  await page.getByTestId('route-failures').fill('3')
  await page.getByTestId('route-timeout').fill('30000')
  await page.getByTestId('route-error-rate').fill('50')
  await page.getByTestId('route-enabled').selectOption('true')

  const saved = page.waitForResponse(
    (response) =>
      response.url().endsWith('/api/v1/admin/models/route-policy') &&
      response.request().method() === 'PUT'
  )
  await page.getByTestId('route-save').click()
  expect((await saved).ok()).toBeTruthy()
  await expect(page.getByTestId('route-hint')).toHaveText('路由策略已保存')
  await page.getByTestId('route-modal-close').click()
  await expect(page.getByTestId('route-modal')).toBeHidden()
  await expect(page.getByTestId('route-policy')).toContainText('自动回退已启用')
  await expect(page.getByTestId('route-active')).toHaveText((primary as ModelVo).modelName)

  // 还原策略为关闭并删除临时备用模型（路由字段由 teardown 快照恢复）。
  await page.getByTestId('route-open').click()
  await page.getByTestId('route-enabled').selectOption('false')
  const restored = page.waitForResponse(
    (response) =>
      response.url().endsWith('/api/v1/admin/models/route-policy') &&
      response.request().method() === 'PUT'
  )
  await page.getByTestId('route-save').click()
  expect((await restored).ok()).toBeTruthy()
  await page.getByTestId('route-modal-close').click()

  await deleteModel(page, backupId)
})

test('AC-71 should show quota usage and persist alert threshold', async ({ page }) => {
  await openModelTab(page)
  const models = await apiGet<ModelVo[]>(page, '/api/v1/admin/models')
  const primary = models.find((model) => model.status === 'ENABLED')
  expect(primary, '需存在一个已启用模型用于配额校验').toBeTruthy()
  const quota = await apiGet<QuotaVo>(
    page,
    `/api/v1/admin/models/${(primary as ModelVo).modelId}/quota`
  )

  const quotaText =
    quota.monthlyTokenQuota >= 1_000_000
      ? `${(quota.monthlyTokenQuota / 1_000_000).toFixed(2)}M`
      : quota.monthlyTokenQuota.toLocaleString('zh-CN')
  await expect(page.getByTestId('quota-usage')).toContainText(`/ ${quotaText} tokens`)
  await expect(page.getByTestId('quota-panel')).toContainText(
    `配额达到 ${Number(quota.alertThresholdPct)}% 时自动提醒管理员，达到 100% 暂停非核心任务调用`
  )

  await page.getByTestId('quota-open').click()
  await expect(page.getByTestId('quota-modal')).toBeVisible()
  await expect(page.getByTestId('quota-amount')).toHaveValue(String(quota.monthlyTokenQuota))
  await expect(page.getByTestId('quota-threshold')).toHaveValue(
    String(Number(quota.alertThresholdPct))
  )

  // 仅以当前值保存，验证配置落库与回显，不改变真实配额。
  const saved = page.waitForResponse(
    (response) =>
      response.url().endsWith(`/api/v1/admin/models/${(primary as ModelVo).modelId}/quota`) &&
      response.request().method() === 'PUT'
  )
  await page.getByTestId('quota-save').click()
  expect((await saved).ok()).toBeTruthy()
  await expect(page.getByTestId('quota-hint')).toHaveText('配额与预警配置已保存')
  await page.getByTestId('quota-modal-close').click()
  await expect(page.getByTestId('quota-modal')).toBeHidden()
})
