<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import {
  correctJobFamily,
  deleteDataRecord,
  fetchCleanRules,
  fetchQualityIssues,
  fetchQualityLedger,
  fetchQualityOverview,
  fetchRecordTraceability,
  updateCleanRule,
  updateDataRecord,
  updateDuplicateFlag,
  type CleanRule,
  type QualityIssue,
  type QualityLedgerItem,
  type QualityOverview,
  type RecordTraceability
} from '../api/dataQuality'
import { ApiError } from '../types/api'

/**
 * 数据质量管理页：问题清单/清洗规则/治理台账 + 按记录 ID 定位后的编辑/删除/重复标记/岗位族校正。
 * AI 协同/软数智云标记为 AI 打标结果，页面不提供修改入口（INV-04）；维护操作写入质量台账与操作日志。
 * 视觉对齐 prototype.html `data-page="quality"`：4 KPI + 8/4 栅格 + 精确定位维护卡。
 * Implements: spec.md#REQ-57、AC-59、REQ-11、AC-13、INV-04；plan.md#3.1 /data-quality、#3.2 /api/v1/data/records/**。
 */

const JOB_FAMILIES = [
  { value: 'SOFTWARE_RD', label: '软件研发' },
  { value: 'DATA_AI', label: '数据与 AI' },
  { value: 'TEST_OPS', label: '测试运维' },
  { value: 'PRODUCT_DESIGN', label: '产品设计' }
]

const overview = ref<QualityOverview | null>(null)
const issues = ref<QualityIssue[]>([])
const rules = ref<CleanRule[]>([])
const ledger = ref<QualityLedgerItem[]>([])
const qualityError = ref('')
const ruleUpdating = ref<string | null>(null)

const recordIdInput = ref('')
const locatedId = ref<number | null>(null)
const trace = ref<RecordTraceability | null>(null)
const message = ref('')
const duplicate = ref(false)
const jobFamily = ref('')

const form = reactive({
  companyName: '',
  jobName: '',
  workLocation: '',
  publishDate: '',
  industry: '',
  salary: '',
  jobText: '',
  educationRequirement: '',
  workExperience: ''
})

const breakdownText = computed(() => {
  const data = overview.value
  return data ? `重复 ${data.duplicateCount} · 缺失 ${data.missingCount} · 未匹配 ${data.unmatchedCount}` : '—'
})

/** 问题记录清单分页：一页 5 条。 */
const ISSUE_PAGE_SIZE = 5
const issuePage = ref(1)
const issuePageCount = computed(() => Math.max(1, Math.ceil(issues.value.length / ISSUE_PAGE_SIZE)))
const pagedIssues = computed(() => {
  const start = (issuePage.value - 1) * ISSUE_PAGE_SIZE
  return issues.value.slice(start, start + ISSUE_PAGE_SIZE)
})

watch(
  () => issues.value.length,
  () => {
    if (issuePage.value > issuePageCount.value) {
      issuePage.value = issuePageCount.value
    }
  }
)

async function loadQuality(): Promise<void> {
  qualityError.value = ''
  try {
    const [overviewData, issueData, ruleData, ledgerData] = await Promise.all([
      fetchQualityOverview(),
      fetchQualityIssues(),
      fetchCleanRules(),
      fetchQualityLedger()
    ])
    overview.value = overviewData
    issues.value = issueData
    rules.value = ruleData
    ledger.value = ledgerData.records
  } catch (error) {
    qualityError.value = toMessage(error)
  }
}

async function toggleRule(rule: CleanRule): Promise<void> {
  ruleUpdating.value = rule.ruleCode
  try {
    await updateCleanRule(rule.ruleCode, !rule.enabled)
    await loadQuality()
  } catch (error) {
    message.value = toMessage(error)
  } finally {
    ruleUpdating.value = null
  }
}

function issueTypeLabel(type: string): string {
  if (type === 'DUPLICATE') {
    return '重复记录'
  }
  if (type === 'MISSING') {
    return '字段缺失'
  }
  return '行业未匹配'
}

function issueTypeClass(type: string): string {
  if (type === 'DUPLICATE') {
    return 'bg-[#fff5e6] text-[#94651e]'
  }
  if (type === 'MISSING') {
    return 'bg-[#fbeef0] text-[#a04452]'
  }
  return 'bg-[#f8f1e6] text-[#8c6428]'
}

async function editIssue(id: number): Promise<void> {
  recordIdInput.value = String(id)
  await locate()
  document.querySelector('[data-testid="dq-maintain"]')?.scrollIntoView({ behavior: 'smooth' })
}

async function markIssueDuplicate(id: number): Promise<void> {
  try {
    await updateDuplicateFlag(id, true)
    message.value = `记录 ${id} 已标记重复，操作已记入审计留痕（操作日志）`
    await loadQuality()
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function removeIssue(id: number): Promise<void> {
  try {
    await deleteDataRecord(id)
    message.value = `记录 ${id} 已删除，操作已记入审计留痕（操作日志）`
    await loadQuality()
  } catch (error) {
    message.value = toMessage(error)
  }
}

function exportLedger(): void {
  const header = '问题类型,导入批次,记录数,处理动作,规则,处理人,处理时间\n'
  const rows = ledger.value.map((item) =>
    [item.issueType, item.importTaskCode, item.recordCount, item.action,
      item.ruleCode ?? '', item.handledBy ?? '', item.handledAt].join(','))
  const blob = new Blob([header + rows.join('\n')], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = 'data-quality-ledger.csv'
  link.click()
  URL.revokeObjectURL(url)
}

async function locate(): Promise<void> {
  const id = Number(recordIdInput.value)
  if (!Number.isInteger(id) || id <= 0) {
    message.value = '请输入合法的记录 ID'
    return
  }
  try {
    const result = await fetchRecordTraceability(id)
    locatedId.value = id
    trace.value = result
    message.value = `已定位记录 ${id}`
  } catch (error) {
    locatedId.value = null
    trace.value = null
    message.value = toMessage(error)
  }
}

async function save(): Promise<void> {
  if (!requireLocated()) {
    return
  }
  if (!form.companyName.trim() || !form.jobName.trim()
      || !form.workLocation.trim() || !form.publishDate.trim()) {
    message.value = '请填写必填字段：公司名称/岗位名称/工作地点/发布日期'
    return
  }
  try {
    await updateDataRecord(locatedId.value as number, {
      companyName: form.companyName.trim(),
      jobName: form.jobName.trim(),
      workLocation: form.workLocation.trim(),
      publishDate: form.publishDate.trim(),
      industry: form.industry.trim(),
      salary: form.salary.trim(),
      jobText: form.jobText.trim(),
      educationRequirement: form.educationRequirement.trim(),
      workExperience: form.workExperience.trim()
    })
    message.value = '记录已保存，操作已记入审计留痕（操作日志）'
    await loadQuality()
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function remove(): Promise<void> {
  if (!requireLocated()) {
    return
  }
  try {
    await deleteDataRecord(locatedId.value as number)
    message.value = '记录已删除，操作已记入审计留痕（操作日志）'
    locatedId.value = null
    trace.value = null
    await loadQuality()
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function saveDuplicate(): Promise<void> {
  if (!requireLocated()) {
    return
  }
  try {
    await updateDuplicateFlag(locatedId.value as number, duplicate.value)
    message.value = duplicate.value
      ? '已重新标记重复，操作已记入审计留痕（操作日志）'
      : '已取消重复标记，记录重新进入统计，操作已记入审计留痕（操作日志）'
    await loadQuality()
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function saveJobFamily(): Promise<void> {
  if (!requireLocated()) {
    return
  }
  if (!jobFamily.value) {
    message.value = '请选择岗位族后再校正'
    return
  }
  try {
    await correctJobFamily(locatedId.value as number, jobFamily.value)
    message.value = '岗位族校正已生效（以人工结果为准），操作已记入审计留痕（操作日志）'
    await loadQuality()
  } catch (error) {
    message.value = toMessage(error)
  }
}

function requireLocated(): boolean {
  if (locatedId.value === null) {
    message.value = '请先输入记录 ID 并定位后再维护'
    return false
  }
  return true
}

function toMessage(error: unknown): string {
  return error instanceof ApiError ? error.message : '操作失败，请稍后重试'
}

onMounted(loadQuality)
</script>

<template>
  <div class="app-page mx-auto w-full max-w-[1560px] px-6 py-5 pb-8" data-testid="data-quality-view">
    <section class="flex flex-wrap items-start justify-between gap-4">
      <div>
        <div class="flex items-center gap-2 text-[10px] text-[#687e92]">
          <span class="rounded-sm bg-[#eaf3fc] px-2 py-1 font-medium text-[#195d91]">数据治理</span>
          <span>去重 → 校验 → 清洗 → 台账留痕</span>
        </div>
        <h2 class="mt-2.5 text-[25px] font-semibold tracking-tight text-[#112a45]">数据质量管理</h2>
        <p class="mt-1.5 text-[12px] text-[#6a7d90]">
          治理导入数据中的重复记录、缺失字段与行业未匹配问题，所有维护动作写入治理台账。
        </p>
      </div>
      <button
        class="flex h-8 items-center gap-1.5 rounded-md border border-[#cfdbe8] bg-white px-3 text-[11px] font-medium text-[#34516d] hover:bg-[#f7fafc]"
        type="button"
        data-testid="quality-export-ledger"
        @click="exportLedger"
      >
        <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-export-linear" /></svg>
        导出台账
      </button>
    </section>

    <p v-if="qualityError" class="mt-3 rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c]" data-testid="quality-error">{{ qualityError }}</p>

    <section class="mt-4 grid grid-cols-2 gap-3.5 xl:grid-cols-4">
      <article class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="flex items-center justify-between"><span class="text-[11px] text-[#677b8f]">待处理问题</span><svg class="ic text-[18px] text-[#b17b2b]" aria-hidden="true"><use href="#i-filter-bold-duotone" /></svg></div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]" data-testid="quality-pending">{{ overview?.pendingCount ?? '—' }}</div>
        <div class="mt-1 text-[10px] text-[#8c9ba9]" data-testid="quality-breakdown">{{ breakdownText }}</div>
      </article>
      <article class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="flex items-center justify-between"><span class="text-[11px] text-[#677b8f]">重复记录</span><svg class="ic text-[18px] text-[#5b6db7]" aria-hidden="true"><use href="#i-database-bold-duotone" /></svg></div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]" data-testid="quality-duplicate">{{ overview?.duplicateCount ?? '—' }}</div>
        <div class="mt-1 text-[10px] text-[#8c9ba9]">按职位指纹判定</div>
      </article>
      <article class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="flex items-center justify-between"><span class="text-[11px] text-[#677b8f]">清洗规则</span><svg class="ic text-[18px] text-[#218376]" aria-hidden="true"><use href="#i-check-circle-bold" /></svg></div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]" data-testid="quality-rules">{{ overview?.ruleTotal ?? '—' }}</div>
        <div class="mt-1 text-[10px] text-[#8c9ba9]">启用 {{ overview?.ruleEnabled ?? 0 }} · 停用 {{ overview?.ruleDisabled ?? 0 }}</div>
      </article>
      <article class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="flex items-center justify-between"><span class="text-[11px] text-[#677b8f]">本周处置</span><svg class="ic text-[18px] text-[#2d78aa]" aria-hidden="true"><use href="#i-chart-square-bold-duotone" /></svg></div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]" data-testid="quality-weekly">{{ overview?.weeklyHandledCount ?? '—' }}</div>
        <div class="mt-1 text-[10px] text-[#9b8a72]">留痕率 {{ overview?.traceRatePercent === null || overview?.traceRatePercent === undefined ? '无法计算' : `${overview.traceRatePercent}%` }}</div>
      </article>
    </section>

    <section class="mt-4 grid grid-cols-12 gap-4">
      <article class="col-span-12 overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-8" data-testid="quality-issue-list">
        <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] px-4 py-3">
          <div>
            <h3 class="text-[13px] font-semibold text-[#17344f]">问题记录清单</h3>
            <p class="mt-0.5 text-[10px] text-[#8b9aa9]">支持编辑、标记重复与删除；操作写入右侧台账</p>
          </div>
          <span class="text-[9px] text-[#8a99a7]">
            共 {{ overview?.pendingCount ?? issues.length }} 条<template v-if="issues.length < (overview?.pendingCount ?? 0)">（展示前 {{ issues.length }} 条）</template>
          </span>
        </div>
        <div class="overflow-x-auto">
          <table class="w-full min-w-[820px] border-collapse text-left">
            <thead class="bg-[#f7f9fb] text-[10px] text-[#718396]">
              <tr>
                <th class="px-4 py-2.5 font-medium">记录编码</th>
                <th class="px-3 py-2.5 font-medium">岗位 / 企业</th>
                <th class="px-3 py-2.5 font-medium">问题类型</th>
                <th class="px-3 py-2.5 font-medium">来源</th>
                <th class="px-3 py-2.5 font-medium">状态</th>
                <th class="px-4 py-2.5 text-right font-medium">操作</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-[#edf2f6] text-[10px] text-[#455b6f]">
              <tr v-for="issue in pagedIssues" :key="issue.id" class="hover:bg-[#fafcfe]" data-testid="quality-issue-row">
                <td class="px-4 py-2.5 font-medium text-[#2c4a60]">QA-{{ issue.publishDate?.slice(0, 4) }}-{{ String(issue.id).padStart(4, '0') }}</td>
                <td class="px-3 py-2.5">
                  <div class="font-medium text-[#2f4b62]">{{ issue.jobName || '（空）' }}</div>
                  <div class="mt-0.5 text-[8px] text-[#94a2af]">{{ issue.companyName || '（空）' }}</div>
                </td>
                <td class="px-3 py-2.5"><span class="rounded-sm px-1.5 py-0.5 text-[9px]" :class="issueTypeClass(issue.issueType)">{{ issueTypeLabel(issue.issueType) }}</span></td>
                <td class="px-3 py-2.5">{{ issue.sourceChannel || '—' }}</td>
                <td class="px-3 py-2.5"><span class="rounded-sm border border-[#f0dcb8] bg-[#fffaf1] px-1.5 py-0.5 text-[9px] text-[#9c6a22]">待处理</span></td>
                <td class="px-4 py-2.5 text-right">
                  <button class="mr-2 text-[9px] text-[#236a9b] hover:underline" type="button" :data-testid="`quality-edit-${issue.id}`" @click="editIssue(issue.id)">编辑</button>
                  <button class="mr-2 text-[9px] text-[#a45f35] hover:underline" type="button" :data-testid="`quality-mark-${issue.id}`" @click="markIssueDuplicate(issue.id)">标记重复</button>
                  <button class="text-[9px] text-[#a04452] hover:underline" type="button" :data-testid="`quality-delete-${issue.id}`" @click="removeIssue(issue.id)">删除</button>
                </td>
              </tr>
              <tr v-if="issues.length === 0">
                <td colspan="6" class="px-4 py-6 text-center text-[10px] text-[#93a1af]">暂无待处理问题</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div
          v-if="issuePageCount > 1"
          class="flex items-center justify-between border-t border-[#edf2f7] px-4 py-2.5 text-[9px] text-[#7b8b9a]"
          data-testid="quality-issue-pagination"
        >
          <span>第 {{ issuePage }} / {{ issuePageCount }} 页 · 共 {{ issues.length }} 条</span>
          <div class="flex items-center gap-1.5">
            <button
              class="rounded border border-[#cfdfea] px-2 py-1 text-[8px] text-[#2c6a91] disabled:cursor-not-allowed disabled:opacity-50"
              type="button"
              data-testid="quality-issue-prev"
              :disabled="issuePage <= 1"
              @click="issuePage -= 1"
            >
              上一页
            </button>
            <button
              class="rounded border border-[#cfdfea] px-2 py-1 text-[8px] text-[#2c6a91] disabled:cursor-not-allowed disabled:opacity-50"
              type="button"
              data-testid="quality-issue-next"
              :disabled="issuePage >= issuePageCount"
              @click="issuePage += 1"
            >
              下一页
            </button>
          </div>
        </div>
      </article>

      <aside class="col-span-12 space-y-4 xl:col-span-4">
        <article class="rounded-md border border-[#dbe5ef] bg-white p-4" data-testid="quality-rules-card">
          <div class="flex items-center gap-2"><div class="h-4 w-1 rounded-full bg-[#1b659f]"></div><h3 class="text-[13px] font-semibold text-[#17344f]">清洗规则</h3></div>
          <div class="mt-3 space-y-2">
            <div v-for="rule in rules" :key="rule.ruleCode" class="flex items-center justify-between rounded-sm bg-[#f7fafc] px-2.5 py-2" data-testid="quality-rule-item">
              <span class="truncate pr-2 text-[9.5px] text-[#4d6579]">{{ rule.ruleName }}</span>
              <button
                class="shrink-0 rounded-sm px-1.5 py-0.5 text-[8px] disabled:opacity-60"
                :class="rule.enabled ? 'bg-[#eaf7f1] text-[#177f59]' : 'bg-[#f0f3f6] text-[#647b8c]'"
                type="button"
                :disabled="ruleUpdating === rule.ruleCode"
                :data-testid="`quality-rule-toggle-${rule.ruleCode}`"
                @click="toggleRule(rule)"
              >
                {{ rule.enabled ? '启用' : '停用' }}
              </button>
            </div>
            <p v-if="rules.length === 0" class="text-[9px] text-[#93a1af]">暂无清洗规则</p>
          </div>
        </article>

        <article class="rounded-md border border-[#dbe5ef] bg-white p-4" data-testid="quality-ledger-card">
          <div class="flex items-center justify-between">
            <div class="flex items-center gap-2"><div class="h-4 w-1 rounded-full bg-[#1b659f]"></div><h3 class="text-[13px] font-semibold text-[#17344f]">治理台账</h3></div>
            <span class="text-[8px] text-[#8b9aa9]">最近 {{ ledger.length }} 条</span>
          </div>
          <div class="mt-3 space-y-1.5 text-[9px] text-[#6b7f90]" data-testid="quality-ledger-list">
            <p v-if="ledger.length === 0" class="text-[9px] text-[#93a1af]">暂无本次操作记录。</p>
            <div v-for="item in ledger" :key="item.id" class="flex items-start justify-between gap-2">
              <span class="min-w-0 truncate">{{ item.action }} · {{ item.issueType }}</span>
              <span class="shrink-0 text-[#93a1ae]">{{ item.handledAt?.replace('T', ' ').slice(0, 16) }}</span>
            </div>
          </div>
        </article>
      </aside>
    </section>

    <section class="mt-4 rounded-md border border-[#dbe5ef] bg-white p-4" data-testid="dq-maintain">
      <div class="flex items-center gap-2"><div class="h-4 w-1 rounded-full bg-[#1b659f]"></div><h3 class="text-[13px] font-semibold text-[#17344f]">按记录精确定位与维护</h3></div>
      <div class="mt-3 flex flex-wrap items-end gap-2">
        <label class="text-[10px] text-[#5b7286]">记录 ID
          <input id="dq-record-id" v-model="recordIdInput" class="mt-1 block h-8 w-[150px] rounded border border-[#d5e0ea] px-2.5 text-[11px] outline-none" data-testid="dq-record-id" placeholder="输入岗位记录 ID" />
        </label>
        <button class="h-8 rounded bg-[#0f5b95] px-3 text-[10px] font-medium text-white hover:bg-[#0b4b7c]" type="button" data-testid="dq-locate" @click="locate">定位</button>
        <span class="text-[9px] text-[#93a1af]">维护动作均记入操作日志</span>
      </div>

      <p v-if="message" class="mt-2 rounded-sm bg-[#fffaf1] px-2.5 py-1.5 text-[10px] text-[#9c6a22]" data-testid="dq-message">{{ message }}</p>

      <section v-if="trace" class="mt-3 rounded-sm border border-[#e1eaf2] bg-[#f8fbfd] p-3" data-testid="dq-trace">
        <div class="text-[10px] font-semibold text-[#2a4c66]">数据溯源</div>
        <div class="mt-1.5 grid grid-cols-1 gap-1 text-[9px] text-[#667b8d] xl:grid-cols-3">
          <span>来源渠道：{{ trace.sourceChannel }}</span>
          <span>采集/导入时间：{{ trace.collectedAt }}</span>
          <span>原始链接：{{ trace.sourceUrl }}</span>
        </div>
      </section>

      <div class="mt-4 grid grid-cols-12 gap-3">
        <div class="col-span-12 xl:col-span-8">
          <div class="text-[10px] font-semibold text-[#36566e]">编辑记录</div>
          <div class="mt-2 grid grid-cols-2 gap-2 xl:grid-cols-3">
            <input v-model="form.companyName" class="h-8 rounded border border-[#d5e0ea] px-2.5 text-[10px] outline-none" data-testid="dq-form-company" placeholder="公司名称（必填）" aria-label="公司名称" />
            <input v-model="form.jobName" class="h-8 rounded border border-[#d5e0ea] px-2.5 text-[10px] outline-none" data-testid="dq-form-job" placeholder="岗位名称（必填）" aria-label="岗位名称" />
            <input v-model="form.workLocation" class="h-8 rounded border border-[#d5e0ea] px-2.5 text-[10px] outline-none" data-testid="dq-form-city" placeholder="工作地点（必填）" aria-label="工作地点" />
            <input v-model="form.publishDate" class="h-8 rounded border border-[#d5e0ea] px-2.5 text-[10px] outline-none" data-testid="dq-form-date" placeholder="发布日期（必填）" aria-label="发布日期" />
            <input v-model="form.industry" class="h-8 rounded border border-[#d5e0ea] px-2.5 text-[10px] outline-none" data-testid="dq-form-industry" placeholder="行业" aria-label="行业" />
            <input v-model="form.salary" class="h-8 rounded border border-[#d5e0ea] px-2.5 text-[10px] outline-none" data-testid="dq-form-salary" placeholder="薪资" aria-label="薪资" />
            <input v-model="form.jobText" class="h-8 rounded border border-[#d5e0ea] px-2.5 text-[10px] outline-none" data-testid="dq-form-jobtext" placeholder="岗位描述" aria-label="岗位描述" />
            <input v-model="form.educationRequirement" class="h-8 rounded border border-[#d5e0ea] px-2.5 text-[10px] outline-none" data-testid="dq-form-education" placeholder="学历要求" aria-label="学历要求" />
            <input v-model="form.workExperience" class="h-8 rounded border border-[#d5e0ea] px-2.5 text-[10px] outline-none" data-testid="dq-form-experience" placeholder="经验要求" aria-label="经验要求" />
          </div>
          <div class="mt-2 flex gap-2">
            <button class="h-8 rounded bg-[#0f5b95] px-3 text-[10px] font-medium text-white" type="button" data-testid="dq-save" @click="save">保存编辑</button>
            <button class="h-8 rounded border border-[#f0c8bf] bg-[#fff4f1] px-3 text-[10px] font-medium text-[#b91c1c]" type="button" data-testid="dq-delete" @click="remove">删除记录</button>
          </div>
        </div>

        <div class="col-span-12 space-y-3 xl:col-span-4">
          <div class="rounded-sm border border-[#e1eaf2] p-3">
            <div class="text-[10px] font-semibold text-[#36566e]">重复标记维护</div>
            <label class="mt-2 flex items-start gap-2 text-[9px] text-[#667b8d]">
              <input v-model="duplicate" class="mt-0.5 accent-[#0f5b96]" type="checkbox" data-testid="dq-duplicate" />
              标记为重复（取消勾选后重新进入统计）
            </label>
            <button class="mt-2 h-7 rounded border border-[#cfdfea] px-2.5 text-[9px] text-[#2c6a91]" type="button" data-testid="dq-duplicate-save" @click="saveDuplicate">保存重复标记</button>
          </div>
          <div class="rounded-sm border border-[#e1eaf2] p-3">
            <div class="text-[10px] font-semibold text-[#36566e]">岗位族人工校正</div>
            <select v-model="jobFamily" class="mt-2 h-8 w-full rounded border border-[#d5e0ea] px-2 text-[10px] outline-none" data-testid="dq-job-family" aria-label="岗位族">
              <option value="">请选择岗位族</option>
              <option v-for="item in JOB_FAMILIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
            <button class="mt-2 h-7 rounded bg-[#0f5b95] px-2.5 text-[9px] text-white" type="button" data-testid="dq-job-family-save" @click="saveJobFamily">保存岗位族</button>
          </div>
        </div>
      </div>

      <p class="mt-3 rounded-sm bg-[#f7fafc] px-2.5 py-1.5 text-[9px] text-[#6b7f90]" data-testid="dq-ai-readonly">
        AI 协同标记与软数智云标记由 AI 打标自动维护，不可人工修改（INV-04）。
      </p>
    </section>

    <footer class="mt-5 flex flex-wrap items-center justify-between gap-2 border-t border-[#dde6ef] pt-3 text-[9px] text-[#8b99a7]">
      <span>产业数据库与人才需求预测系统 · 数据质量管理</span>
      <span>治理动作全程留痕 · 统计口径：去重且未废弃记录</span>
    </footer>
  </div>
</template>
