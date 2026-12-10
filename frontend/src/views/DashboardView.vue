<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AiCollabStructure from '../components/dashboard/AiCollabStructure.vue'
import BottomCards from '../components/dashboard/BottomCards.vue'
import JobTrendChart from '../components/dashboard/JobTrendChart.vue'
import StatCards from '../components/dashboard/StatCards.vue'
import { exportDashboard } from '../api/exports'
import { fetchFilterOptions, type FilterOptions } from '../api/dashboard'
import { useDashboardStore } from '../stores/dashboard'

/**
 * 产业数据看板页：三维筛选 + 趋势范围、4 张指标卡、岗位需求趋势与技能排行、紧缺与 AI 结构、底部明细与质量。
 * 视觉对齐 prototype.html `data-page="dashboard"`：max-w-1560 内容区 + 12 栅格卡片。
 * 分析周期默认取最新有数据周期，页面不提供季度/年度切换；右上角仅保留近 12 月/近 3 年趋势范围。
 * Implements: spec.md#REQ-12~15、REQ-29~36、REQ-38、AC-14、AC-34、AC-35、AC-37、AC-96、AC-97。
 */

const DEFAULT_INDUSTRY = '软件和信息技术'

const store = useDashboardStore()

/** 筛选枚举由后端字典提供；区域/行业取正式数据去重值，岗位族为固定四类。 */
const filterOptions = ref<FilterOptions>({ regions: [], industries: [], jobFamilies: [] })
const filterOptionError = ref('')
const regionOptions = computed(() => ['长三角全域', ...filterOptions.value.regions])
const industryOptions = computed(() => ['全部行业', ...filterOptions.value.industries])
const jobFamilyOptions = computed(() => [
  { value: '', label: '全部岗位' },
  ...filterOptions.value.jobFamilies
])

const region = ref(store.filter.region || '长三角全域')
const industry = ref(store.filter.industry || DEFAULT_INDUSTRY)
const jobFamily = ref(store.filter.jobFamily)
const exportError = ref('')

const trendRange = computed<'month' | 'year'>({
  get: () => store.trendView,
  set: (value) => {
    void store.setTrendView(value)
  }
})
/** 周期展示：2026Q3 → 2026 年第三季度；2026 → 2026 年。 */
const periodLabel = computed(() => {
  const value = store.filter.periodValue
  const quarter = /^(\d{4})Q([1-4])$/.exec(value)
  if (quarter) {
    return `${quarter[1]} 年第${['一', '二', '三', '四'][Number(quarter[2]) - 1]}季度`
  }
  return /^\d{4}$/.test(value) ? `${value} 年` : value
})
const trendSubtitle = computed(
  () => `${store.filter.industry || '全部行业'} · ${store.trendView === 'month' ? '月度' : '年度'}有效职位数`
)
const jobFamilyLabel = computed(
  () => jobFamilyOptions.value.find((option) => option.value === store.filter.jobFamily)?.label ?? '全部岗位'
)
const currentView = computed(() => {
  const parts = [store.filter.region || '长三角全域', store.filter.industry || '全部行业']
  if (store.filter.jobFamily) {
    parts.push(jobFamilyLabel.value)
  }
  return parts.join(' · ')
})

/**
 * 看板 AI 分析状态：由真实加载状态与打标状态驱动，不使用固定文案。
 * Implements: spec.md#REQ-14、REQ-30、INV-09；AC-18/AC-72。
 */
const aiAnalysisState = computed<{ text: string; tone: 'ok' | 'warn' | 'muted' }>(() => {
  if (store.statError) {
    return { text: 'AI 自动分析不可用', tone: 'warn' }
  }
  if (store.statLoading) {
    return { text: 'AI 分析中', tone: 'muted' }
  }
  const cards = store.statCards
  if (!cards) {
    return { text: 'AI 分析待执行', tone: 'muted' }
  }
  if (cards.skillHeat?.labelingInProgress || cards.aiCollab?.labelingInProgress) {
    return { text: 'AI 标注进行中', tone: 'warn' }
  }
  return { text: 'AI 自动分析完成', tone: 'ok' }
})

/** 千分位格式（概览行与原型一致，如 28,416）。 */
function numberText(value: number | undefined): string {
  return value === undefined ? '—' : value.toLocaleString('zh-CN')
}

function applyFilters(): void {
  store.applyFilter({
    region: region.value === '长三角全域' ? '' : region.value,
    industry: industry.value === '全部行业' ? '' : industry.value,
    jobFamily: jobFamily.value
  })
  store.load()
}

/** 导出看板：按当前已应用筛选条件导出 Excel（与看板同口径，REQ-73）。 */
async function exportBoardExcel(): Promise<void> {
  exportError.value = ''
  try {
    const blob = await exportDashboard({
      periodType: store.filter.periodType,
      periodValue: store.filter.periodValue,
      region: store.filter.region || undefined,
      industry: store.filter.industry || undefined,
      jobFamily: store.filter.jobFamily || undefined,
      format: 'excel'
    })
    saveBlob(blob, `dashboard-${store.filter.periodValue}.xlsx`)
  } catch (error) {
    exportError.value = error instanceof Error ? error.message : '导出看板失败，请稍后重试'
  }
}

/** 生成简报：将当前看板整页通过浏览器打印为 PDF（不改变统计口径）。 */
function generateBriefing(): void {
  window.print()
}

function saveBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  URL.revokeObjectURL(url)
}

function errorText(error: { message: string; traceId?: string } | null): string {
  if (!error) {
    return ''
  }
  return `${error.message}（traceId：${error.traceId ?? '无'}）`
}

async function loadFilterOptions(): Promise<void> {
  filterOptionError.value = ''
  try {
    filterOptions.value = await fetchFilterOptions()
  } catch (error) {
    filterOptionError.value = error instanceof Error ? error.message : '筛选字典加载失败，请刷新后重试'
    return
  }
  if (!store.filter.industry) {
    const preferred = filterOptions.value.industries.includes(DEFAULT_INDUSTRY) ? DEFAULT_INDUSTRY : ''
    industry.value = preferred || '全部行业'
    store.applyFilter({ industry: preferred })
  }
}

onMounted(async () => {
  await loadFilterOptions()
  await store.applyLatestPeriodIfDefault()
  await store.load()
})
</script>

<template>
  <div class="dashboard-page mx-auto w-full max-w-[1560px] px-6 py-5 pb-8">
    <section class="flex flex-wrap items-start justify-between gap-4">
      <div>
        <div class="flex flex-wrap items-center gap-2">
          <span class="rounded-sm bg-[#0d4e8c] px-2 py-1 text-[10px] font-medium tracking-wide text-white">重点看板</span>
          <span class="text-[10px] text-[#7f8d9d]">分析周期：{{ periodLabel }}</span>
          <span
            class="flex items-center gap-1 rounded-sm border px-2 py-1 text-[10px]"
            :class="aiAnalysisState.tone === 'ok'
              ? 'border-[#bfe3d4] bg-[#f1faf6] text-[#16805a]'
              : aiAnalysisState.tone === 'warn'
                ? 'border-[#f0d8ac] bg-[#fdf8ef] text-[#a06a12]'
                : 'border-[#d8e2ec] bg-[#f5f8fb] text-[#6a7d90]'"
            data-testid="dashboard-ai-status"
          >
            <svg class="ic text-[11px]" aria-hidden="true"><use href="#i-check-circle-bold" /></svg>
            {{ aiAnalysisState.text }}
          </span>
        </div>
        <h2 class="mt-2.5 text-[25px] font-semibold tracking-tight text-[#112a45]">长三角软件产业人才需求总览</h2>
        <p class="mt-1.5 text-[12px] text-[#6a7d90]" data-testid="dashboard-scope-label">
          聚焦软件和信息技术产业，覆盖
          <span class="num">{{ numberText(store.statCards?.enterpriseCoverage.cityCount) }}</span> 个城市、
          <span class="num">{{ numberText(store.statCards?.enterpriseCoverage.companyCount) }}</span> 家企业与
          <span class="num">{{ numberText(store.statCards?.jobDemand.totalJobs) }}</span> 条有效招聘记录。
        </p>
      </div>
      <div class="flex flex-wrap items-center gap-2">
        <select
          v-model="trendRange"
          class="h-8 rounded-md border border-[#d5e0eb] bg-white px-2.5 text-[11px] text-[#344b61] outline-none"
          data-testid="dashboard-trend-range"
        >
          <option value="month">近 12 月</option>
          <option value="year">近 3 年</option>
        </select>
        <button
          class="flex h-8 items-center gap-1.5 rounded-md border border-[#cfdbe8] bg-white px-3 text-[11px] font-medium text-[#34516d] hover:bg-[#f7fafc] disabled:opacity-60"
          type="button"
          data-testid="dashboard-export-excel"
          @click="exportBoardExcel"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-export-linear" /></svg>
          导出看板
        </button>
        <button
          class="flex h-8 items-center gap-1.5 rounded-md bg-[#0d5596] px-3 text-[11px] font-medium text-white hover:bg-[#0a467d]"
          type="button"
          data-testid="dashboard-generate-briefing"
          @click="generateBriefing"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-document-add-linear" /></svg>
          生成简报
        </button>
      </div>
    </section>
    <p v-if="exportError" class="mt-2 text-[10px] text-[#a8382f]" data-testid="dashboard-export-error">{{ exportError }}</p>

    <section class="mt-4 flex flex-wrap items-center gap-x-3 gap-y-2 rounded-md border border-[#dbe5ef] bg-white px-4 py-3 shadow-[0_1px_2px_rgba(15,40,70,0.03)]">
      <div class="flex items-center gap-1.5 text-[11px] font-medium text-[#506477]">
        <svg class="ic text-[15px] text-[#1d659c]" aria-hidden="true"><use href="#i-filter-bold-duotone" /></svg>
        筛选条件
      </div>
      <span class="h-4 w-px bg-[#e3eaf1]"></span>
      <label class="text-[11px] text-[#7a8a9b]">区域</label>
      <select
        v-model="region"
        class="h-7 min-w-[112px] rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none"
        data-testid="dashboard-filter-region"
      >
        <option v-for="option in regionOptions" :key="option" :value="option">{{ option }}</option>
      </select>
      <label class="ml-1 text-[11px] text-[#7a8a9b]">行业</label>
      <select
        v-model="industry"
        class="h-7 min-w-[138px] rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none"
        data-testid="dashboard-filter-industry"
      >
        <option v-for="option in industryOptions" :key="option" :value="option">{{ option }}</option>
      </select>
      <label class="ml-1 text-[11px] text-[#7a8a9b]">岗位族</label>
      <select
        v-model="jobFamily"
        class="h-7 min-w-[100px] rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none"
        data-testid="dashboard-filter-jobFamily"
      >
        <option v-for="option in jobFamilyOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
      </select>
      <button
        class="h-7 rounded bg-[#e9f3fc] px-3 text-[11px] font-medium text-[#135d99] hover:bg-[#dceefa]"
        type="button"
        data-testid="dashboard-apply-filter"
        @click="applyFilters"
      >
        应用筛选
      </button>
      <span class="text-[10px] text-[#8b99a8]">数据口径：去重职位数</span>
      <span class="ml-auto flex items-center gap-1.5 text-[10px] text-[#55728d]" data-testid="dashboard-current-view">
        <svg class="ic text-[13px] text-[#2f7eb9]" aria-hidden="true"><use href="#i-database-bold-duotone" /></svg>
        当前视图：{{ currentView }}
      </span>
    </section>
    <p v-if="filterOptionError" class="mt-2 text-[10px] text-[#a8382f]" data-testid="dashboard-filter-options-error">{{ filterOptionError }}</p>

    <div class="mt-4 grid grid-cols-12 gap-4">
      <div class="order-1 col-span-12">
        <p v-if="store.statError" class="rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c]" data-testid="dashboard-stat-error">
          {{ errorText(store.statError) }}
        </p>
        <StatCards
          v-else
          :cards="store.statCards"
          :loading="store.statLoading"
          :empty="store.statEmpty"
        />
      </div>

      <p v-if="store.trendError" class="order-2 col-span-12 rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c]" data-testid="dashboard-trend-error">
        {{ errorText(store.trendError) }}
      </p>
      <JobTrendChart
        v-else
        class="order-2 col-span-12 xl:col-span-8"
        :trend="store.trend"
        :loading="store.trendLoading"
        :empty="store.trendEmpty"
        :subtitle="trendSubtitle"
      >
        <template #toolbar>
          <div class="flex rounded border border-[#dce5ee] bg-[#f7f9fb] p-0.5">
            <button
              class="rounded px-2 py-1 text-[10px]"
              :class="store.trendView === 'month' ? 'bg-white font-medium text-[#1d5c8f] shadow-sm' : 'text-[#7b8b9b]'"
              type="button"
              data-testid="dashboard-trend-month"
              @click="store.setTrendView('month')"
            >
              近 12 月
            </button>
            <button
              class="rounded px-2 py-1 text-[10px]"
              :class="store.trendView === 'year' ? 'bg-white font-medium text-[#1d5c8f] shadow-sm' : 'text-[#7b8b9b]'"
              type="button"
              data-testid="dashboard-trend-year"
              @click="store.setTrendView('year')"
            >
              近 3 年
            </button>
          </div>
        </template>
      </JobTrendChart>

      <BottomCards
        :data="store.bottomCards"
        :filter="store.filter"
        :loading="store.bottomLoading"
        :empty="store.bottomEmpty"
        :job-details="store.jobDetails"
        :job-page="store.jobDetailPage"
        :job-page-count="store.jobDetailPageCount"
        :job-loading="store.jobDetailLoading"
        :job-error="store.jobDetailError"
        @job-page-change="store.setJobDetailPage"
      >
        <template #middle>
          <p v-if="store.bottomError" class="order-4 col-span-12 rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c]" data-testid="dashboard-bottom-error">
            {{ errorText(store.bottomError) }}
          </p>
          <article
            class="order-6 col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] lg:col-span-4"
            data-testid="emerging-warnings-card"
          >
            <div class="flex items-center justify-between">
              <div class="flex items-center gap-2.5">
                <div class="h-4 w-1 rounded-full bg-[#b56728]"></div>
                <div>
                  <h3 class="text-[13px] font-semibold text-[#17344f]">新兴技能预警</h3>
                  <p class="mt-0.5 text-[10px] text-[#8b9aa9]">需求增速超过课程供给能力</p>
                </div>
              </div>
              <span class="flex items-center gap-1 rounded-sm bg-[#fff7ec] px-2 py-1 text-[9px] text-[#a2641d]">
                <span class="h-1.5 w-1.5 rounded-full bg-[#e3a13b]"></span>
                {{ store.emergingWarnings?.length ?? 0 }} 项需关注
              </span>
            </div>
            <p v-if="store.emergingWarningsLoading" class="py-4 text-center text-[11px] text-[#7b8b9c]" data-testid="emerging-warnings-loading">
              加载中…
            </p>
            <p v-else-if="store.emergingWarningsEmpty" class="py-4 text-center text-[11px] text-[#7b8b9c]" data-testid="emerging-warnings-empty">暂无预警技能</p>
            <div v-else-if="store.emergingWarnings && store.emergingWarnings.length > 0" class="mt-3 divide-y divide-[#eef2f6]">
              <div
                v-for="warning in store.emergingWarnings"
                :key="warning.skillName"
                class="py-2.5"
                data-testid="emerging-warning-item"
              >
                <div class="flex items-start justify-between gap-2">
                  <div>
                    <div class="text-[11px] font-medium text-[#324c62]" data-testid="emerging-warning-name">{{ warning.skillName }}</div>
                    <div class="mt-1 flex items-center gap-1.5 text-[9px] text-[#8d9baa]">
                      <span
                        class="rounded-sm px-1"
                        :class="warning.warningLevel === '高预警'
                          ? 'bg-[#fdeeea] text-[#ad4f3c]'
                          : 'bg-[#fff6e6] text-[#976518]'"
                        data-testid="emerging-warning-level"
                      >
                        {{ warning.warningLevel }}
                      </span>
                      课程覆盖率 {{ warning.courseCoveragePercent === null ? '不可用' : `${warning.courseCoveragePercent}%` }}
                    </div>
                  </div>
                  <span
                    class="num text-[11px] font-semibold"
                    :class="warning.warningLevel === '高预警' ? 'text-[#bb5437]' : 'text-[#aa7422]'"
                    data-testid="emerging-warning-growth"
                  >
                    {{ warning.growthPercent === null ? '无法计算' : `+${warning.growthPercent.toFixed(1)}%` }}
                  </span>
                </div>
              </div>
            </div>
            <p v-else class="py-4 text-[11px] text-[#7b8b9c]" data-testid="emerging-warnings-unavailable">预警数据暂不可用</p>
            <p v-if="store.emergingWarningsError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="dashboard-emerging-warnings-error">
              {{ errorText(store.emergingWarningsError) }}
            </p>
            <div class="mt-1 flex items-start gap-1.5 rounded-sm bg-[#fbf8f2] px-2.5 py-2 text-[9px] leading-4 text-[#7d6f5b]">
              <svg class="ic mt-0.5 shrink-0 text-[12px] text-[#b38743]" aria-hidden="true"><use href="#i-info-circle-linear" /></svg>
              建议在下一年度培养方案中优先补充高预警技能对应的课程模块。
            </div>
          </article>

          <AiCollabStructure
            class="order-7 col-span-12 lg:col-span-3"
            :data="store.statCards?.aiCollab"
            :loading="store.statLoading"
            :empty="store.statEmpty"
          />
        </template>
      </BottomCards>
    </div>

    <footer class="mt-5 flex flex-wrap items-center justify-between gap-2 border-t border-[#dde6ef] pt-3 text-[9px] text-[#8b99a7]">
      <span>产业数据库与人才需求预测系统 · 南京工业职业技术大学计算机与软件学院（人工智能学院）</span>
      <span>数据周期 {{ store.filter.periodValue }} · 统计口径：去重有效职位数 · 仅供专业建设决策参考</span>
    </footer>
  </div>
</template>
