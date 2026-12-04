<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import type { PeriodType } from '../api/dashboard'
import ExportActions from '../components/ExportActions.vue'
import AiCollabStructure from '../components/dashboard/AiCollabStructure.vue'
import BottomCards from '../components/dashboard/BottomCards.vue'
import JobTrendChart from '../components/dashboard/JobTrendChart.vue'
import StatCards from '../components/dashboard/StatCards.vue'
import { exportDashboard, type ExportFormat } from '../api/exports'
import { usePeriodFilter } from '../composables/usePeriodFilter'
import { useDashboardStore } from '../stores/dashboard'

/**
 * 产业数据看板页：周期与三维筛选、4 张指标卡、岗位需求趋势与技能排行、紧缺与 AI 结构、底部明细与质量。
 * 视觉对齐 prototype.html `data-page="dashboard"`：max-w-1560 内容区 + 12 栅格卡片。
 * Implements: spec.md#REQ-12~15、REQ-29~36、REQ-38、AC-14、AC-34、AC-35、AC-37、AC-96、AC-97。
 */

const JOB_FAMILIES = [
  { value: '', label: '不限' },
  { value: 'SOFTWARE_RD', label: '软件研发' },
  { value: 'DATA_AI', label: '数据与 AI' },
  { value: 'TEST_OPS', label: '测试运维' },
  { value: 'PRODUCT_DESIGN', label: '产品设计' }
]

const store = useDashboardStore()
const period = usePeriodFilter()

const initialPeriod = period.parse(store.filter.periodValue)
const periodType = ref<PeriodType>(store.filter.periodType)
const year = ref(initialPeriod.year)
const quarter = ref(initialPeriod.quarter)
const region = ref(store.filter.region)
const industry = ref(store.filter.industry)
const jobFamily = ref(store.filter.jobFamily)

const currentPeriodValue = computed(() =>
  period.toPeriodValue(periodType.value, year.value, quarter.value)
)
const scopeLabel = computed(
  () => store.statCards?.jobDemand.dataScopeLabel ?? '去重职位数'
)
const jobFamilyLabel = computed(
  () => JOB_FAMILIES.find((option) => option.value === store.filter.jobFamily)?.label ?? '不限'
)
const currentView = computed(() =>
  [
    store.filter.periodValue,
    store.filter.region || '全部区域',
    store.filter.industry || '全部行业',
    jobFamilyLabel.value
  ].join(' · ')
)

watch([periodType, year, quarter], () => {
  const periodValue = currentPeriodValue.value
  if (periodType.value === store.filter.periodType && periodValue === store.filter.periodValue) {
    return
  }
  store.setPeriod(periodType.value, periodValue)
  store.load()
})

function applyFilters(): void {
  store.applyFilter({
    region: region.value.trim(),
    industry: industry.value.trim(),
    jobFamily: jobFamily.value
  })
  store.load()
}

/** 看板统计报告导出：按当前已应用筛选条件导出 PDF/Excel（与看板同口径，REQ-73）。 */
function exportBoard(format: ExportFormat): Promise<Blob> {
  return exportDashboard({
    periodType: store.filter.periodType,
    periodValue: store.filter.periodValue,
    region: store.filter.region || undefined,
    industry: store.filter.industry || undefined,
    jobFamily: store.filter.jobFamily || undefined,
    format
  })
}

function errorText(error: { message: string; traceId?: string } | null): string {
  if (!error) {
    return ''
  }
  return `${error.message}（traceId：${error.traceId ?? '无'}）`
}

onMounted(async () => {
  await store.applyLatestPeriodIfDefault()
  // 周期回退后同步下拉/输入框，避免界面仍显示自然周期默认值。
  const applied = period.parse(store.filter.periodValue)
  periodType.value = store.filter.periodType
  year.value = applied.year
  quarter.value = applied.quarter
  await store.load()
})
</script>

<template>
  <div class="mx-auto w-full max-w-[1560px] px-6 py-5 pb-8">
    <section class="flex flex-wrap items-start justify-between gap-4">
      <div>
        <div class="flex flex-wrap items-center gap-2">
          <span class="rounded-sm bg-[#0d4e8c] px-2 py-1 text-[10px] font-medium tracking-wide text-white">重点看板</span>
          <span class="text-[10px] text-[#7f8d9d]">分析周期：{{ store.filter.periodValue }}</span>
          <span class="flex items-center gap-1 rounded-sm border border-[#bfe3d4] bg-[#f1faf6] px-2 py-1 text-[10px] text-[#16805a]">
            <svg class="ic text-[11px]" aria-hidden="true"><use href="#i-check-circle-bold" /></svg>
            数据口径：{{ scopeLabel }}
          </span>
        </div>
        <h2 class="mt-2.5 text-[25px] font-semibold tracking-tight text-[#112a45]">长三角软件产业人才需求总览</h2>
        <p class="mt-1.5 text-[12px] text-[#6a7d90]" data-testid="dashboard-scope-label">
          聚焦软件和信息技术产业，覆盖
          <span class="num">{{ store.statCards?.enterpriseCoverage.cityCount ?? '—' }}</span> 个城市、
          <span class="num">{{ store.statCards?.enterpriseCoverage.companyCount ?? '—' }}</span> 家企业与
          <span class="num">{{ store.statCards?.jobDemand.totalJobs ?? '—' }}</span> 条有效招聘记录（数据口径：{{ scopeLabel }}）。
        </p>
      </div>
      <div class="flex flex-wrap items-center gap-2">
        <ExportActions
          :handler="exportBoard"
          :filename-base="`dashboard-${store.filter.periodValue}`"
          pdf-label="导出看板 PDF"
          excel-label="导出看板 Excel"
        />
      </div>
    </section>

    <section class="mt-4 flex flex-wrap items-center gap-x-3 gap-y-2 rounded-md border border-[#dbe5ef] bg-white px-4 py-3 shadow-[0_1px_2px_rgba(15,40,70,0.03)]">
      <div class="flex items-center gap-1.5 text-[11px] font-medium text-[#506477]">
        <svg class="ic text-[15px] text-[#1d659c]" aria-hidden="true"><use href="#i-filter-bold-duotone" /></svg>
        筛选条件
      </div>
      <span class="h-4 w-px bg-[#e3eaf1]"></span>
      <div class="flex items-center gap-1.5">
        <label class="text-[11px] text-[#7a8a9b]">周期</label>
        <select v-model="periodType" class="h-7 rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none" data-testid="dashboard-period-type">
          <option value="QUARTER">季度</option>
          <option value="YEAR">年度</option>
        </select>
        <select v-model.number="year" class="h-7 rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none" data-testid="dashboard-period-year">
          <option v-for="option in period.years" :key="option" :value="option">{{ option }}</option>
        </select>
        <select
          v-if="periodType === 'QUARTER'"
          v-model.number="quarter"
          class="h-7 rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none"
          data-testid="dashboard-period-quarter"
        >
          <option v-for="option in period.quarters" :key="option" :value="option">Q{{ option }}</option>
        </select>
      </div>

      <div class="flex items-center gap-1.5">
        <label class="text-[11px] text-[#7a8a9b]">区域</label>
        <input v-model="region" class="h-7 w-[112px] rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none" placeholder="全部区域" data-testid="dashboard-filter-region" />
      </div>
      <div class="flex items-center gap-1.5">
        <label class="text-[11px] text-[#7a8a9b]">行业</label>
        <input v-model="industry" class="h-7 w-[126px] rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none" placeholder="全部行业" data-testid="dashboard-filter-industry" />
      </div>
      <div class="flex items-center gap-1.5">
        <label class="text-[11px] text-[#7a8a9b]">岗位族</label>
        <select v-model="jobFamily" class="h-7 w-[100px] rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none" data-testid="dashboard-filter-jobFamily">
          <option v-for="option in JOB_FAMILIES" :key="option.value" :value="option.value">{{ option.label }}</option>
        </select>
      </div>
      <button
        class="h-7 rounded bg-[#e9f3fc] px-3 text-[11px] font-medium text-[#135d99] hover:bg-[#dceefa]"
        type="button"
        data-testid="dashboard-apply-filter"
        @click="applyFilters"
      >
        应用筛选
      </button>
      <span class="ml-auto flex items-center gap-1.5 text-[10px] text-[#55728d]" data-testid="dashboard-current-view">
        <svg class="ic text-[13px] text-[#2f7eb9]" aria-hidden="true"><use href="#i-database-bold-duotone" /></svg>
        当前视图：{{ currentView }}
      </span>
    </section>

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
      >
        <template #middle>
          <p v-if="store.bottomError" class="order-4 col-span-12 rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c]" data-testid="dashboard-bottom-error">
            {{ errorText(store.bottomError) }}
          </p>
          <article
            class="order-6 col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] lg:col-span-4"
            data-testid="shortage-card"
          >
            <div class="flex items-center justify-between">
              <div class="flex items-center gap-2.5">
                <div class="h-4 w-1 rounded-full bg-[#b56728]"></div>
                <div>
                  <h3 class="text-[13px] font-semibold text-[#17344f]">技能紧缺双向</h3>
                  <p class="mt-0.5 text-[10px] text-[#8b9aa9]">课程供给与岗位需求缺口</p>
                </div>
              </div>
              <span class="flex items-center gap-1 rounded-sm bg-[#fff7ec] px-2 py-1 text-[9px] text-[#a2641d]">
                <span class="h-1.5 w-1.5 rounded-full bg-[#e3a13b]"></span>
                缺口指标
              </span>
            </div>
            <p v-if="store.trendLoading || store.shortageLoading" class="py-4 text-center text-[11px] text-[#7b8b9c]" data-testid="shortage-loading">
              加载中…
            </p>
            <p v-else-if="store.trendEmpty" class="py-4 text-center text-[11px] text-[#7b8b9c]" data-testid="shortage-empty">暂无数据</p>
            <div v-else-if="store.shortage" class="mt-3 divide-y divide-[#eef2f6]">
              <div class="flex items-center justify-between py-2.5">
                <div>
                  <div class="text-[11px] font-medium text-[#324c62]" data-testid="shortage-course-only-label">课程有、岗位无</div>
                  <div class="mt-1 text-[9px] text-[#8d9baa]">课程已覆盖但岗位未提出的技能</div>
                </div>
                <span class="num text-[18px] font-semibold text-[#1e6c9f]" data-testid="shortage-course-only">
                  {{ store.shortage.courseOnlyCount }}
                </span>
              </div>
              <div class="flex items-center justify-between py-2.5">
                <div>
                  <div class="text-[11px] font-medium text-[#324c62]" data-testid="shortage-job-only-label">岗位要、课程无</div>
                  <div class="mt-1 text-[9px] text-[#8d9baa]">岗位要求但课程尚未覆盖的技能</div>
                </div>
                <span class="num text-[18px] font-semibold text-[#bb5437]" data-testid="shortage-job-only">
                  {{ store.shortage.jobOnlyCount }}
                </span>
              </div>
            </div>
            <p v-else class="py-4 text-[11px] text-[#7b8b9c]" data-testid="shortage-unavailable">紧缺指标暂不可用，请稍后重试</p>
            <p v-if="store.shortageError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="dashboard-shortage-error">
              {{ errorText(store.shortageError) }}
            </p>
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
      <span>数据周期 {{ store.filter.periodValue }} · 统计口径：{{ scopeLabel }} · 仅供专业建设决策参考</span>
    </footer>
  </div>
</template>
