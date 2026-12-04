<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  changeModelStatus,
  createModel,
  deleteModel,
  fetchModelQuota,
  fetchModels,
  fetchRoutePolicy,
  saveModelQuota,
  saveRoutePolicy,
  testModelConnection,
  type ModelConnectionTest,
  type ModelItem,
  type ModelQuotaInfo,
  type ModelStatusAction
} from '../../api/models'
import { toAsyncError, type AsyncErrorState } from '../../composables/useAsyncState'

/**
 * 系统管理-模型配置完整版：模型接入列表/新增（Key 密文不可回显）/启停、
 * 路由策略（主备/触发条件/启停）、配额与预警（阈值/通知方式）、调用量（已用 token）统计。
 * Implements: spec.md#REQ-67、REQ-68、REQ-69、AC-69、AC-70、AC-71；plan.md#3.1 /admin。
 */

const models = ref<ModelItem[]>([])
const listLoading = ref(false)
const listError = ref<AsyncErrorState | null>(null)

const form = reactive({
  modelName: '',
  provider: '',
  accessType: 'API' as 'API' | 'LOCAL',
  baseUrl: '',
  apiKey: '',
  remark: ''
})
const saving = ref(false)
const saveError = ref<AsyncErrorState | null>(null)
const saveHint = ref('')

const policy = reactive({
  primaryModelId: '' as string,
  backupModelId: '' as string,
  consecutiveFailures: 3 as number | null,
  timeoutMillis: 5000 as number | null,
  errorRatePct: 50 as number | null,
  enabled: false,
  activeModelId: null as number | null
})
const policySaving = ref(false)
const policyError = ref<AsyncErrorState | null>(null)
const policyHint = ref('')

const quotaModelId = ref('')
const quota = ref<ModelQuotaInfo | null>(null)
const quotaLoading = ref(false)
const quotaError = ref<AsyncErrorState | null>(null)
const quotaForm = reactive({
  monthlyTokenQuota: 0 as number | null,
  alertThresholdPct: 80 as number | null,
  notifyMethod: 'IN_APP'
})
const quotaSaving = ref(false)
const quotaHint = ref('')

const usagePercent = computed(() => {
  if (!quota.value || !quota.value.monthlyTokenQuota) {
    return null
  }
  return ((quota.value.usedTokens ?? 0) * 100) / quota.value.monthlyTokenQuota
})

const testing = ref<Record<number, boolean>>({})
const testResults = ref<Record<number, ModelConnectionTest>>({})

function messageOf(cause: unknown): AsyncErrorState {
  return toAsyncError(cause)
}

function percentText(value: number | null): string {
  return value === null ? '无数据' : `${value.toFixed(1)}%`
}

async function loadModels(): Promise<void> {
  listLoading.value = true
  listError.value = null
  try {
    models.value = await fetchModels()
    // 默认选中首个模型，直接展示本月用量（与原型右侧“模型用量”一致）。
    if (models.value.length > 0 && !models.value.some((model) => String(model.modelId) === quotaModelId.value)) {
      quotaModelId.value = String(models.value[0]?.modelId ?? '')
      await loadQuota()
    }
  } catch (cause) {
    models.value = []
    listError.value = messageOf(cause)
  } finally {
    listLoading.value = false
  }
}

async function loadPolicy(): Promise<void> {
  try {
    const current = await fetchRoutePolicy()
    policy.primaryModelId = current.primaryModelId === null ? '' : String(current.primaryModelId)
    policy.backupModelId = current.backupModelId === null ? '' : String(current.backupModelId)
    policy.consecutiveFailures = current.consecutiveFailures
    policy.timeoutMillis = current.timeoutMillis
    policy.errorRatePct = current.errorRatePct
    policy.enabled = current.enabled
    policy.activeModelId = current.activeModelId
  } catch (cause) {
    policyError.value = messageOf(cause)
  }
}

async function submitModel(): Promise<void> {
  saveError.value = null
  saveHint.value = ''
  if (!form.modelName.trim() || !form.provider.trim() || !form.baseUrl.trim()) {
    saveError.value = { message: '请填写模型名称、服务商与 Base URL', code: 'PARAM_INVALID' }
    return
  }
  if (!form.apiKey.trim()) {
    saveError.value = { message: '请填写 API Key', code: 'PARAM_INVALID' }
    return
  }
  saving.value = true
  try {
    await createModel({
      modelName: form.modelName.trim(),
      provider: form.provider.trim(),
      accessType: form.accessType,
      baseUrl: form.baseUrl.trim(),
      apiKey: form.apiKey.trim(),
      remark: form.remark.trim() || undefined
    })
    // Key 已密文保存，界面立即清空且不再回显（AC-69）。
    form.apiKey = ''
    form.modelName = ''
    form.baseUrl = ''
    form.remark = ''
    saveHint.value = '模型已保存并进入灰度验证'
    await loadModels()
  } catch (cause) {
    saveError.value = messageOf(cause)
  } finally {
    saving.value = false
  }
}

async function toggleStatus(model: ModelItem): Promise<void> {
  const action: ModelStatusAction = model.status === 'ENABLED' ? 'DISABLE' : 'ENABLE'
  try {
    await changeModelStatus(model.modelId, action)
    await loadModels()
  } catch (cause) {
    listError.value = messageOf(cause)
  }
}

async function removeModel(model: ModelItem): Promise<void> {
  const confirmed = window.confirm(
    `确认删除模型「${model.modelName}」？\n模型配置与配额将一并删除，调用日志保留。`
  )
  if (!confirmed) {
    return
  }
  try {
    await deleteModel(model.modelId)
    if (quotaModelId.value === String(model.modelId)) {
      quotaModelId.value = ''
      quota.value = null
    }
    await loadModels()
    await loadPolicy()
  } catch (cause) {
    listError.value = messageOf(cause)
  }
}

async function runConnectivityTest(model: ModelItem): Promise<void> {
  testing.value = { ...testing.value, [model.modelId]: true }
  try {
    const result = await testModelConnection(model.modelId)
    testResults.value = { ...testResults.value, [model.modelId]: result }
  } catch (cause) {
    testResults.value = {
      ...testResults.value,
      [model.modelId]: {
        modelId: model.modelId,
        success: false,
        latencyMs: 0,
        message: messageOf(cause).message
      }
    }
  } finally {
    testing.value = { ...testing.value, [model.modelId]: false }
  }
}

function toNullableNumber(value: string): number | null {
  if (value === '') {
    return null
  }
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : null
}

async function submitPolicy(): Promise<void> {
  policySaving.value = true
  policyError.value = null
  policyHint.value = ''
  try {
    const saved = await saveRoutePolicy({
      primaryModelId: policy.primaryModelId === '' ? null : Number(policy.primaryModelId),
      backupModelId: policy.backupModelId === '' ? null : Number(policy.backupModelId),
      consecutiveFailures: policy.consecutiveFailures,
      timeoutMillis: policy.timeoutMillis,
      errorRatePct: policy.errorRatePct,
      enabled: policy.enabled
    })
    policy.activeModelId = saved.activeModelId
    policyHint.value = '路由策略已保存'
  } catch (cause) {
    policyError.value = messageOf(cause)
  } finally {
    policySaving.value = false
  }
}

async function loadQuota(): Promise<void> {
  quotaError.value = null
  quotaHint.value = ''
  if (!quotaModelId.value) {
    quota.value = null
    return
  }
  quotaLoading.value = true
  try {
    const info = await fetchModelQuota(Number(quotaModelId.value))
    quota.value = info
    quotaForm.monthlyTokenQuota = info.monthlyTokenQuota
    quotaForm.alertThresholdPct = info.alertThresholdPct
    quotaForm.notifyMethod = info.notifyMethod ?? 'IN_APP'
  } catch (cause) {
    quota.value = null
    quotaError.value = messageOf(cause)
  } finally {
    quotaLoading.value = false
  }
}

async function submitQuota(): Promise<void> {
  if (!quotaModelId.value) {
    quotaError.value = { message: '请选择模型', code: 'PARAM_INVALID' }
    return
  }
  quotaSaving.value = true
  quotaError.value = null
  quotaHint.value = ''
  try {
    quota.value = await saveModelQuota(Number(quotaModelId.value), {
      monthlyTokenQuota: quotaForm.monthlyTokenQuota,
      alertThresholdPct: quotaForm.alertThresholdPct,
      notifyMethod: quotaForm.notifyMethod
    })
    quotaHint.value = '配额与预警配置已保存'
  } catch (cause) {
    quotaError.value = messageOf(cause)
  } finally {
    quotaSaving.value = false
  }
}

onMounted(() => {
  void loadModels()
  void loadPolicy()
})
</script>

<template>
  <section class="model-config" data-testid="model-config-panel">
    <h3 class="page-title">AI 大模型配置</h3>

    <div class="model-grid">
    <div class="block" data-testid="model-list">
      <h3>大模型接入配置</h3>
      <p class="muted">配置分析、抽取、报告生成等场景使用的模型与调用参数</p>
      <p v-if="listLoading" class="muted">加载中…</p>
      <p v-else-if="listError" class="error" data-testid="model-list-error">{{ listError.message }}</p>
      <p v-else-if="models.length === 0" class="muted" data-testid="model-empty">暂无模型</p>
      <table v-else class="data-table">
        <thead>
          <tr>
            <th>模型名称</th>
            <th>服务商</th>
            <th>接入方式</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="model in models" :key="model.modelId" data-testid="model-row">
            <td>{{ model.modelName }}</td>
            <td>{{ model.provider }}</td>
            <td>{{ model.accessType }}</td>
            <td data-testid="model-status">{{ model.statusLabel }}</td>
            <td class="ops">
              <button
                type="button"
                :data-testid="`model-test-${model.modelId}`"
                :disabled="testing[model.modelId]"
                @click="runConnectivityTest(model)"
              >
                {{ testing[model.modelId] ? '测试中…' : '测试连通性' }}
              </button>
              <button
                type="button"
                :data-testid="`model-${model.status === 'ENABLED' ? 'disable' : 'enable'}-${model.modelId}`"
                @click="toggleStatus(model)"
              >
                {{ model.status === 'ENABLED' ? '停用' : '启用' }}
              </button>
              <button
                type="button"
                class="danger"
                :data-testid="`model-delete-${model.modelId}`"
                @click="removeModel(model)"
              >
                删除
              </button>
              <span
                v-if="testResults[model.modelId]"
                :class="['test-result', testResults[model.modelId].success ? 'ok' : 'fail']"
                :data-testid="`model-test-result-${model.modelId}`"
              >
                {{ testResults[model.modelId].message }}（{{ testResults[model.modelId].latencyMs }}ms）
              </span>
            </td>
          </tr>
        </tbody>
      </table>

      <form class="form-grid" @submit.prevent="submitModel">
        <label>
          模型名称
          <input v-model="form.modelName" data-testid="model-name-input" />
        </label>
        <label>
          服务商
          <input v-model="form.provider" data-testid="model-provider-input" />
        </label>
        <label>
          接入方式
          <select v-model="form.accessType" data-testid="model-access-select">
            <option value="API">API</option>
            <option value="LOCAL">本地推理</option>
          </select>
        </label>
        <label>
          Base URL
          <input v-model="form.baseUrl" data-testid="model-base-url-input" />
        </label>
        <label>
          API Key
          <input
            v-model="form.apiKey"
            data-testid="model-api-key-input"
            type="password"
            autocomplete="new-password"
            placeholder="保存后不可再查看"
          />
        </label>
        <label>
          备注
          <input v-model="form.remark" data-testid="model-remark-input" />
        </label>
        <p v-if="saveError" class="error" data-testid="model-save-error">{{ saveError.message }}</p>
        <p v-if="saveHint" class="hint" data-testid="model-save-hint">{{ saveHint }}</p>
        <div class="actions">
          <button type="submit" data-testid="model-submit" :disabled="saving">保存模型</button>
        </div>
      </form>
    </div>

    <div class="block" data-testid="route-policy">
      <h3>路由策略（主备与触发条件）</h3>
      <form class="form-grid" @submit.prevent="submitPolicy">
        <label>
          主模型
          <select v-model="policy.primaryModelId" data-testid="route-primary">
            <option value="">未设置</option>
            <option v-for="model in models" :key="model.modelId" :value="String(model.modelId)">
              {{ model.modelName }}
            </option>
          </select>
        </label>
        <label>
          备用模型
          <select v-model="policy.backupModelId" data-testid="route-backup">
            <option value="">未设置</option>
            <option v-for="model in models" :key="model.modelId" :value="String(model.modelId)">
              {{ model.modelName }}
            </option>
          </select>
        </label>
        <label>
          连续失败次数
          <input v-model.number="policy.consecutiveFailures" data-testid="route-failures" type="number" min="1" />
        </label>
        <label>
          超时阈值（毫秒）
          <input v-model.number="policy.timeoutMillis" data-testid="route-timeout" type="number" min="1" />
        </label>
        <label>
          错误率阈值（%）
          <input v-model.number="policy.errorRatePct" data-testid="route-error-rate" type="number" min="0" max="100" />
        </label>
        <label class="checkbox">
          <input v-model="policy.enabled" data-testid="route-enabled" type="checkbox" />
          启用自动回退
        </label>
        <p v-if="policyError" class="error" data-testid="route-error">{{ policyError.message }}</p>
        <p v-if="policyHint" class="hint" data-testid="route-hint">{{ policyHint }}</p>
        <p v-if="policy.activeModelId !== null" class="muted" data-testid="route-active">
          当前生效模型：{{ policy.activeModelId }}
        </p>
        <div class="actions">
          <button type="submit" data-testid="route-save" :disabled="policySaving">保存策略</button>
        </div>
      </form>
    </div>

    <div class="block" data-testid="quota-panel">
      <h3>模型用量</h3>
      <p class="muted">本月 token 调用量与配额使用情况</p>
      <label class="inline">
        模型
        <select v-model="quotaModelId" data-testid="quota-model" @change="loadQuota">
          <option value="">请选择</option>
          <option v-for="model in models" :key="model.modelId" :value="String(model.modelId)">
            {{ model.modelName }}
          </option>
        </select>
      </label>
      <p v-if="quotaLoading" class="muted">加载中…</p>
      <p v-if="quotaError" class="error" data-testid="quota-error">{{ quotaError.message }}</p>
      <p v-if="quota" class="usage" data-testid="quota-usage">
        本月调用量（tokens）：{{ quota.usedTokens ?? '无数据' }} / {{ quota.monthlyTokenQuota ?? '未设置' }}
        （{{ percentText(usagePercent) }}）
      </p>
      <div v-if="quota" class="usage-bar">
        <span :style="{ width: `${Math.min(100, usagePercent ?? 0)}%` }" />
      </div>
      <form class="form-grid" @submit.prevent="submitQuota">
        <label>
          月度 token 配额
          <input v-model.number="quotaForm.monthlyTokenQuota" data-testid="quota-amount" type="number" min="0" />
        </label>
        <label>
          预警阈值（%）
          <input v-model.number="quotaForm.alertThresholdPct" data-testid="quota-threshold" type="number" min="0" max="100" />
        </label>
        <label>
          通知方式
          <select v-model="quotaForm.notifyMethod" data-testid="quota-notify">
            <option value="IN_APP">站内通知</option>
            <option value="EMAIL">邮件</option>
          </select>
        </label>
        <p v-if="quotaHint" class="hint" data-testid="quota-hint">{{ quotaHint }}</p>
        <div class="actions">
          <button type="submit" data-testid="quota-save" :disabled="quotaSaving">保存配额</button>
        </div>
      </form>
    </div>
    </div>
  </section>
</template>

<style scoped>
.model-config {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.page-title {
  margin: 0;
  font-size: 15px;
  color: #111827;
}

.model-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.5fr) minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.block {
  padding: 18px;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  background: #fff;
  color: #111827;
}

.block[data-testid='model-list'] {
  grid-column: 1;
  grid-row: 1;
}

.block[data-testid='quota-panel'] {
  grid-column: 2;
  grid-row: 1;
}

.block[data-testid='route-policy'] {
  grid-column: 1 / -1;
  grid-row: 2;
}

.block > h3 {
  margin: 0 0 4px;
  font-size: 15px;
}

.block > p.muted {
  margin: 0 0 8px;
  font-size: 12px;
}

.usage-bar {
  height: 8px;
  margin: 6px 0 12px;
  border-radius: 999px;
  background: #eef2f8;
  overflow: hidden;
}

.usage-bar span {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: #2f6bff;
}

@media (max-width: 1100px) {
  .model-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .block[data-testid='model-list'],
  .block[data-testid='quota-panel'],
  .block[data-testid='route-policy'] {
    grid-column: 1;
    grid-row: auto;
  }
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 12px;
  margin-top: 12px;
}

.form-grid label {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.form-grid .checkbox {
  flex-direction: row;
  align-items: center;
  gap: 8px;
}

.form-grid .actions {
  grid-column: 1 / -1;
}

.inline {
  display: inline-flex;
  gap: 8px;
  align-items: center;
}

.data-table {
  width: 100%;
  border-collapse: collapse;
  margin-bottom: 12px;
}

.data-table th,
.data-table td {
  border: 1px solid #eef0f3;
  padding: 6px 8px;
  text-align: left;
}

.ops {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
}

.test-result {
  font-size: 12px;
}

.test-result.ok {
  color: #15803d;
}

.test-result.fail {
  color: #b91c1c;
}

.danger {
  color: #b91c1c;
  border-color: #fca5a5;
}

.usage {
  color: #1d4ed8;
}

.hint {
  color: #1d4ed8;
}

.muted {
  color: #6b7280;
}

.error {
  color: #b91c1c;
}
</style>
