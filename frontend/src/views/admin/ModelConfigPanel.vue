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
/** 各模型当月配额与用量：列表「本月调用」列与右侧「模型用量」共用。 */
const quotas = ref<Record<number, ModelQuotaInfo>>({})

const addOpen = ref(false)
const routeOpen = ref(false)
const quotaOpen = ref(false)

const BAR_COLORS = ['#1d679d', '#c08b42', '#2b8d6e', '#8c7cb3']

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

/** 右侧「模型用量」逐条进度：仅展示已成功读取配额的模型。 */
const usageRows = computed(() =>
  models.value
    .map((model, index) => {
      const info = quotas.value[model.modelId]
      if (!info) {
        return null
      }
      const quotaTotal = info.monthlyTokenQuota ?? 0
      const used = info.usedTokens ?? 0
      const percent = quotaTotal > 0 ? Math.min(100, (used * 100) / quotaTotal) : null
      return {
        modelId: model.modelId,
        modelName: model.modelName,
        used,
        quotaTotal,
        percent,
        remaining: quotaTotal > 0 ? Math.max(0, quotaTotal - used) : null,
        color: BAR_COLORS[index % BAR_COLORS.length]
      }
    })
    .filter((row): row is NonNullable<typeof row> => row !== null)
)

const usageTotal = computed(() => {
  const rows = usageRows.value
  const used = rows.reduce((sum, row) => sum + row.used, 0)
  const quotaSum = rows.reduce((sum, row) => sum + row.quotaTotal, 0)
  return {
    used,
    quota: quotaSum,
    percent: quotaSum > 0 ? (used * 100) / quotaSum : null,
    remaining: quotaSum > 0 ? Math.max(0, quotaSum - used) : null
  }
})

const primaryModelName = computed(() => modelNameOf(policy.primaryModelId))
const backupModelName = computed(() => modelNameOf(policy.backupModelId))
const activeModelName = computed(() => modelNameOf(policy.activeModelId))

function modelNameOf(modelId: number | string | null): string {
  if (modelId === null || modelId === '') {
    return '未设置'
  }
  const id = Number(modelId)
  return models.value.find((model) => model.modelId === id)?.modelName ?? `模型 ${id}`
}

/** token 数量展示：1M 以上用 M 计，其余千分位。 */
function tokenText(value: number | null): string {
  if (value === null || value === undefined) {
    return '—'
  }
  if (value >= 1_000_000) {
    return `${(value / 1_000_000).toFixed(2)}M`
  }
  return value.toLocaleString('zh-CN')
}

function openQuota(modelId?: number): void {
  if (modelId !== undefined) {
    quotaModelId.value = String(modelId)
    void loadQuota()
  }
  quotaOpen.value = true
}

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
    // 并行读取各模型当月配额/用量：列表「本月调用」与右侧「模型用量」共用同一份数据。
    const entries = await Promise.all(
      models.value.map(async (model) => {
        try {
          return [model.modelId, await fetchModelQuota(model.modelId)] as const
        } catch {
          return null
        }
      })
    )
    quotas.value = Object.fromEntries(entries.filter((entry) => entry !== null)) as Record<number, ModelQuotaInfo>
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
    addOpen.value = false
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
    const saved = await saveModelQuota(Number(quotaModelId.value), {
      monthlyTokenQuota: quotaForm.monthlyTokenQuota,
      alertThresholdPct: quotaForm.alertThresholdPct,
      notifyMethod: quotaForm.notifyMethod
    })
    quota.value = saved
    // 同步右侧「模型用量」与列表「本月调用」数据源，保存后立即生效，无需刷新页面。
    quotas.value = { ...quotas.value, [Number(quotaModelId.value)]: saved }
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
  <section class="grid grid-cols-12 gap-4" data-testid="model-config-panel">
    <article class="col-span-12 overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-8" data-testid="model-list">
      <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] px-4 py-3">
        <div>
          <h3 class="text-[13px] font-semibold text-[#17344f]">大模型接入配置</h3>
          <p class="mt-0.5 text-[10px] text-[#8b9aa9]">配置分析、抽取、报告生成等场景使用的模型与调用参数</p>
        </div>
        <div class="flex items-center gap-2">
          <button
            class="h-7 rounded border border-[#d6e2ec] px-2.5 text-[9px] text-[#315c7f] hover:bg-[#f7fafc]"
            type="button"
            data-testid="model-route-open"
            @click="routeOpen = true"
          >
            路由策略
          </button>
          <button
            class="flex h-7 items-center gap-1 rounded bg-[#eef6fc] px-2.5 text-[9px] text-[#22638e] hover:bg-[#e2f0fa]"
            type="button"
            data-testid="model-add-open"
            @click="addOpen = true"
          >
            <svg class="ic text-[12px]" aria-hidden="true"><use href="#i-add-circle-linear" /></svg>
            新增模型
          </button>
        </div>
      </div>

      <p v-if="listLoading" class="px-4 py-4 text-center text-[9px] text-[#93a1af]">加载中…</p>
      <p v-else-if="listError" class="mx-4 mt-2 rounded-sm border border-[#efc7c3] bg-[#fdf4f3] px-3 py-2 text-[9px] text-[#a8382f]" data-testid="model-list-error">
        {{ listError.message }}
      </p>
      <p v-else-if="models.length === 0" class="px-4 py-4 text-center text-[9px] text-[#93a1af]" data-testid="model-empty">暂无模型</p>
      <div v-else class="overflow-x-auto">
        <table class="w-full min-w-[560px] border-collapse text-left">
          <thead class="bg-[#f7f9fb] text-[9px] text-[#718396]">
            <tr>
              <th class="px-4 py-2.5 font-medium">模型 / 服务商</th>
              <th class="px-3 py-2.5 text-right font-medium">本月调用</th>
              <th class="px-3 py-2.5 font-medium">状态</th>
              <th class="px-4 py-2.5 text-right font-medium">操作</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-[#edf2f6] text-[9.5px] text-[#455b6f]">
            <tr v-for="model in models" :key="model.modelId" class="hover:bg-[#fafcfe]" data-testid="model-row">
              <td class="px-4 py-2.5">
                <div class="flex items-center gap-2">
                  <span class="grid h-6 w-6 place-items-center rounded bg-[#eaf4fc]">
                    <svg class="ic text-[13px] text-[#2a709f]" aria-hidden="true"><use href="#i-cpu-bolt-bold-duotone" /></svg>
                  </span>
                  <div>
                    <div class="font-medium text-[#2c4a60]" data-testid="model-name">{{ model.modelName }}</div>
                    <div class="text-[8px] text-[#94a2af]">
                      {{ model.provider }} · {{ model.accessType === 'LOCAL' ? '本地推理' : 'API 接口' }}
                    </div>
                  </div>
                </div>
                <p
                  v-if="testResults[model.modelId]"
                  class="mt-1 text-[8px]"
                  :class="testResults[model.modelId].success ? 'text-[#177f59]' : 'text-[#a8382f]'"
                  :data-testid="`model-test-result-${model.modelId}`"
                >
                  {{ testResults[model.modelId].message }}（{{ testResults[model.modelId].latencyMs }}ms）
                </p>
              </td>
              <td class="num px-3 py-2.5 text-right">{{ tokenText(quotas[model.modelId]?.usedTokens ?? null) }}</td>
              <td class="px-3 py-2.5" data-testid="model-status">
                <span
                  class="rounded-sm border px-1.5 py-0.5 text-[8px]"
                  :class="model.status === 'ENABLED'
                    ? 'border-[#cfe3d9] bg-[#f2fbf7] text-[#177f59]'
                    : model.status === 'GREY'
                      ? 'border-[#f0ddb8] bg-[#fff9ed] text-[#96661e]'
                      : 'border-[#dae2ea] bg-[#f5f7f9] text-[#748696]'"
                >
                  {{ model.statusLabel }}
                </span>
              </td>
              <td class="px-4 py-2.5 text-right">
                <button
                  class="mr-2 text-[8.5px] text-[#236a9b] hover:underline"
                  type="button"
                  :data-testid="`model-config-${model.modelId}`"
                  @click="openQuota(model.modelId)"
                >
                  配置
                </button>
                <button
                  class="mr-2 text-[8.5px] hover:underline"
                  :class="model.status === 'ENABLED' ? 'text-[#a45f35]' : 'text-[#1a7d5b]'"
                  type="button"
                  :data-testid="`model-${model.status === 'ENABLED' ? 'disable' : 'enable'}-${model.modelId}`"
                  @click="toggleStatus(model)"
                >
                  {{ model.status === 'ENABLED' ? '停用' : '启用' }}
                </button>
                <button
                  class="mr-2 text-[8.5px] text-[#236a9b] hover:underline disabled:opacity-40"
                  type="button"
                  :data-testid="`model-test-${model.modelId}`"
                  :disabled="testing[model.modelId]"
                  @click="runConnectivityTest(model)"
                >
                  {{ testing[model.modelId] ? '测试中…' : '测试' }}
                </button>
                <button
                  class="text-[8.5px] text-[#a45f35] hover:underline"
                  type="button"
                  :data-testid="`model-delete-${model.modelId}`"
                  @click="removeModel(model)"
                >
                  删除
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </article>

    <aside class="col-span-12 space-y-4 xl:col-span-4">
      <article class="rounded-md border border-[#dbe5ef] bg-white p-4" data-testid="route-policy">
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-2">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <h3 class="text-[13px] font-semibold text-[#17344f]">运行状态</h3>
          </div>
          <span
            class="rounded-sm px-1.5 py-0.5 text-[8px]"
            :class="policy.enabled ? 'bg-[#eaf7f1] text-[#1a7d5b]' : 'bg-[#f0f3f6] text-[#647b8c]'"
          >
            {{ policy.enabled ? '自动回退已启用' : '自动回退未启用' }}
          </span>
        </div>

        <div class="mt-2.5 space-y-2 text-[9px]">
          <div class="flex items-center justify-between">
            <span class="text-[#7b8da0]">主模型</span>
            <span class="text-[#36536a]">{{ primaryModelName }}</span>
          </div>
          <div class="flex items-center justify-between">
            <span class="text-[#7b8da0]">备用模型</span>
            <span class="text-[#36536a]">{{ backupModelName }}</span>
          </div>
          <div class="flex items-center justify-between">
            <span class="text-[#7b8da0]">触发条件</span>
            <span class="text-[#36536a]">
              连续失败 {{ policy.consecutiveFailures ?? '—' }} 次 / 超时 {{ policy.timeoutMillis ?? '—' }}ms
            </span>
          </div>
          <div class="flex items-center justify-between">
            <span class="text-[#7b8da0]">当前生效</span>
            <span class="text-[#1d679d]" data-testid="route-active">{{ activeModelName }}</span>
          </div>
        </div>

        <p v-if="policyError" class="mt-2 rounded-sm border border-[#efc7c3] bg-[#fdf4f3] px-3 py-2 text-[9px] text-[#a8382f]" data-testid="route-error">
          {{ policyError.message }}
        </p>

        <button
          class="mt-3 flex h-7 w-full items-center justify-center gap-1 rounded border border-[#d1dfea] bg-[#f9fbfd] text-[9px] text-[#346684] hover:bg-[#f2f8fc]"
          type="button"
          data-testid="route-open"
          @click="routeOpen = true"
        >
          配置路由策略
        </button>
      </article>

      <article class="rounded-md border border-[#dbe5ef] bg-white p-4" data-testid="quota-panel">
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-2">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <h3 class="text-[13px] font-semibold text-[#17344f]">模型用量</h3>
          </div>
          <span class="text-[8px] text-[#8b9aa9]">本月</span>
        </div>

        <div class="mt-3 flex items-end justify-between rounded-sm bg-[#f5f9fd] px-3 py-2.5">
          <div>
            <div class="text-[8px] text-[#7b8da0]">总用量 / 总配额</div>
            <div class="num mt-1 text-[17px] font-semibold text-[#16395a]" data-testid="quota-usage">
              {{ tokenText(usageTotal.used) }}
              <span class="text-[10px] font-normal text-[#7b8da0]">/ {{ tokenText(usageTotal.quota) }} tokens</span>
            </div>
          </div>
          <div class="text-right">
            <div class="num text-[15px] font-semibold text-[#1a6ea8]">{{ percentText(usageTotal.percent) }}</div>
            <div class="text-[8px] text-[#8b9aa9]">剩余 {{ tokenText(usageTotal.remaining) }}</div>
          </div>
        </div>

        <p v-if="quotaLoading" class="mt-2 text-[9px] text-[#93a1af]">加载中…</p>
        <p v-else-if="usageRows.length === 0" class="mt-3 text-[9px] text-[#93a1af]" data-testid="quota-empty">暂无配额数据</p>
        <div v-else class="mt-3.5 space-y-3">
          <div v-for="row in usageRows" :key="row.modelId">
            <div class="flex items-center justify-between text-[9px]">
              <span class="font-medium text-[#3e5d74]">{{ row.modelName }}</span>
              <span class="num text-[#637f93]">已用 {{ tokenText(row.used) }} / {{ tokenText(row.quotaTotal) }}</span>
            </div>
            <div class="mt-1.5 h-2 overflow-hidden rounded-full bg-[#edf2f6]">
              <div class="h-full rounded-full" :style="{ width: `${row.percent ?? 0}%`, background: row.color }"></div>
            </div>
            <div class="mt-1 flex items-center justify-between text-[8px] text-[#93a1ae]">
              <span :class="(row.percent ?? 0) >= 80 ? 'text-[#96661e]' : ''">配额使用 {{ percentText(row.percent) }}</span>
              <span>剩余 {{ tokenText(row.remaining) }}</span>
            </div>
          </div>
        </div>

        <p v-if="quotaError" class="mt-2 rounded-sm border border-[#efc7c3] bg-[#fdf4f3] px-3 py-2 text-[9px] text-[#a8382f]" data-testid="quota-error">
          {{ quotaError.message }}
        </p>

        <div class="mt-3 flex items-center gap-1.5 rounded-sm bg-[#fffaf3] px-2.5 py-2 text-[8px] leading-4 text-[#9b8a72]">
          <svg class="ic shrink-0 text-[11px] text-[#b17b2b]" aria-hidden="true"><use href="#i-bell-bing-linear" /></svg>
          <span>配额达到 {{ quotaForm.alertThresholdPct ?? 80 }}% 时自动提醒管理员，达到 100% 暂停非核心任务调用。</span>
        </div>

        <button
          class="mt-3 flex h-7 w-full items-center justify-center gap-1 rounded border border-[#d1dfea] bg-[#f9fbfd] text-[9px] text-[#346684] hover:bg-[#f2f8fc]"
          type="button"
          data-testid="quota-open"
          @click="openQuota(usageRows[0]?.modelId)"
        >
          调整配额与预警阈值
        </button>
      </article>
    </aside>

    <div v-show="routeOpen" class="fixed inset-0 z-50 flex items-center justify-center overflow-auto bg-[#0b2238]/40 p-6" data-testid="route-modal">
      <div class="w-full max-w-[540px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">模型路由策略</h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">主模型调用异常时自动回落至备用模型，保障分析任务连续</p>
          </div>
          <button class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]" type="button" data-testid="route-modal-close" @click="routeOpen = false">
            <svg class="ic text-[19px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <form class="p-5" @submit.prevent="submitPolicy">
          <div class="grid grid-cols-2 gap-3">
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">主模型</span>
              <select v-model="policy.primaryModelId" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="route-primary">
                <option value="">未设置</option>
                <option v-for="model in models" :key="model.modelId" :value="String(model.modelId)">{{ model.modelName }}</option>
              </select>
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">备用模型</span>
              <select v-model="policy.backupModelId" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="route-backup">
                <option value="">不启用备用模型</option>
                <option v-for="model in models" :key="model.modelId" :value="String(model.modelId)">{{ model.modelName }}</option>
              </select>
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">连续失败次数</span>
              <input v-model.number="policy.consecutiveFailures" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="route-failures" type="number" min="1" />
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">超时阈值（毫秒）</span>
              <input v-model.number="policy.timeoutMillis" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="route-timeout" type="number" min="1" />
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">错误率阈值（%）</span>
              <input v-model.number="policy.errorRatePct" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="route-error-rate" type="number" min="0" max="100" />
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">策略状态</span>
              <select v-model="policy.enabled" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="route-enabled">
                <option :value="true">启用</option>
                <option :value="false">关闭</option>
              </select>
            </label>
          </div>
          <div class="mt-3 flex items-start gap-1.5 rounded-sm bg-[#f4f8fc] px-3 py-2 text-[8.5px] leading-4 text-[#718596]">
            <svg class="ic mt-0.5 shrink-0 text-[11px] text-[#2b7a6a]" aria-hidden="true"><use href="#i-shield-check-linear" /></svg>
            <span>回落期间仍按主模型场景参数执行；主模型恢复后自动切回，并在操作日志中留痕。</span>
          </div>
          <p v-if="policyHint" class="mt-2 text-[9px] text-[#1a7d5b]" data-testid="route-hint">{{ policyHint }}</p>
          <div class="mt-4 flex justify-end gap-2">
            <button class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284] hover:bg-[#f7fafc]" type="button" @click="routeOpen = false">取消</button>
            <button class="flex h-8 items-center gap-1.5 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a] disabled:opacity-60" type="submit" data-testid="route-save" :disabled="policySaving">
              <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-route-linear" /></svg>
              保存策略
            </button>
          </div>
        </form>
      </div>
    </div>

    <div v-show="addOpen" class="fixed inset-0 z-50 flex items-center justify-center overflow-auto bg-[#0b2238]/40 p-6" data-testid="model-add-modal">
      <div class="w-full max-w-[560px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">新增模型接入</h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">填写服务商与密钥信息，保存后先以灰度流量验证</p>
          </div>
          <button class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]" type="button" data-testid="model-add-close" @click="addOpen = false">
            <svg class="ic text-[19px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <form class="p-5" @submit.prevent="submitModel">
          <div class="grid grid-cols-2 gap-3">
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">模型名称</span>
              <input v-model="form.modelName" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="model-name-input" placeholder="如 DeepSeek-V3.2" />
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">服务商</span>
              <input v-model="form.provider" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="model-provider-input" placeholder="如 深度求索" />
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">接入方式</span>
              <select v-model="form.accessType" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="model-access-select">
                <option value="API">API 接口</option>
                <option value="LOCAL">本地推理服务</option>
              </select>
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">备注</span>
              <input v-model="form.remark" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="model-remark-input" placeholder="可补充用途或负责人" />
            </label>
            <label class="col-span-2 block">
              <span class="text-[10px] font-medium text-[#536b7e]">API Base URL</span>
              <input v-model="form.baseUrl" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="model-base-url-input" placeholder="https://api.example.com/v1" />
            </label>
            <label class="col-span-2 block">
              <span class="text-[10px] font-medium text-[#536b7e]">API Key</span>
              <input
                v-model="form.apiKey"
                class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none"
                data-testid="model-api-key-input"
                type="password"
                autocomplete="new-password"
                placeholder="仅以密文存储，保存后不可查看"
              />
            </label>
          </div>
          <p v-if="saveError" class="mt-3 rounded-sm border border-[#efc7c3] bg-[#fdf4f3] px-3 py-2 text-[9px] text-[#a8382f]" data-testid="model-save-error">{{ saveError.message }}</p>
          <p v-if="saveHint" class="mt-3 text-[9px] text-[#1a7d5b]" data-testid="model-save-hint">{{ saveHint }}</p>
          <div class="mt-4 flex justify-end gap-2">
            <button class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284] hover:bg-[#f7fafc]" type="button" @click="addOpen = false">取消</button>
            <button class="flex h-8 items-center gap-1.5 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a] disabled:opacity-60" type="submit" data-testid="model-submit" :disabled="saving">
              <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-add-circle-linear" /></svg>
              保存模型
            </button>
          </div>
        </form>
      </div>
    </div>

    <div v-show="quotaOpen" class="fixed inset-0 z-50 flex items-center justify-center overflow-auto bg-[#0b2238]/40 p-6" data-testid="quota-modal">
      <div class="w-full max-w-[520px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">调整配额与预警阈值</h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">配额按自然月重置，达到阈值后触发站内提醒</p>
          </div>
          <button class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]" type="button" data-testid="quota-modal-close" @click="quotaOpen = false">
            <svg class="ic text-[19px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <form class="p-5" @submit.prevent="submitQuota">
          <div class="grid grid-cols-2 gap-3">
            <label class="col-span-2 block">
              <span class="text-[10px] font-medium text-[#536b7e]">模型</span>
              <select v-model="quotaModelId" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="quota-model" @change="loadQuota">
                <option value="">请选择</option>
                <option v-for="model in models" :key="model.modelId" :value="String(model.modelId)">{{ model.modelName }}</option>
              </select>
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">月度 token 配额</span>
              <input v-model.number="quotaForm.monthlyTokenQuota" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="quota-amount" type="number" min="0" />
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">预警阈值（%）</span>
              <input v-model.number="quotaForm.alertThresholdPct" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="quota-threshold" type="number" min="0" max="100" />
            </label>
            <label class="col-span-2 block">
              <span class="text-[10px] font-medium text-[#536b7e]">通知方式</span>
              <select v-model="quotaForm.notifyMethod" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="quota-notify">
                <option value="IN_APP">站内通知</option>
              </select>
            </label>
          </div>
          <p v-if="quotaHint" class="mt-3 text-[9px] text-[#1a7d5b]" data-testid="quota-hint">{{ quotaHint }}</p>
          <div class="mt-4 flex justify-end gap-2">
            <button class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284] hover:bg-[#f7fafc]" type="button" @click="quotaOpen = false">取消</button>
            <button class="h-8 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a] disabled:opacity-60" type="submit" data-testid="quota-save" :disabled="quotaSaving">
              保存配额
            </button>
          </div>
        </form>
      </div>
    </div>
  </section>
</template>
