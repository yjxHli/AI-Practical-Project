<script setup lang="ts">
import { computed } from 'vue'
import type { AiCollabCard, DashboardStatCards, TrendPoint } from '../../api/dashboard'

/**
 * 看板 4 张指标卡：岗位需求总量、技能标签热度、AI 协同岗位结构、数据覆盖企业。
 * 纯展示组件；视觉对齐 prototype.html KPI 卡（28px 数值 + 图标 + 同比徽标 + 微图）。
 * Implements: spec.md#REQ-13、REQ-14、REQ-30、REQ-31、AC-15~18、AC-72。
 */

const props = defineProps<{
  cards?: DashboardStatCards | null
  loading?: boolean
  empty?: boolean
}>()

function rateText(rate: { computable: boolean; percent: number | null } | null | undefined): string {
  if (!rate || !rate.computable || rate.percent === null || rate.percent === undefined) {
    return '无法计算'
  }
  return `${rate.percent > 0 ? '+' : ''}${rate.percent.toFixed(1)}%`
}

function percentText(value: number | null | undefined): string {
  return value === null || value === undefined ? '无法计算' : value.toFixed(1)
}

function ppBadgeClass(change: AiCollabCard['yoyPp']): string {
  if (!change.computable || change.pp === null || change.pp === undefined) {
    return 'bg-[#f2f4f7] text-[#8b99a8]'
  }
  return change.pp >= 0 ? 'bg-[#edf9f4] text-[#14835c]' : 'bg-[#fdf0ec] text-[#a65a37]'
}

/** 千分位格式（原型数值均带千分位，如 28,416 / 1,204）。 */
function numberText(value: number): string {
  return value.toLocaleString('zh-CN')
}

function coverageText(value: number | null | undefined): string {
  return value === null || value === undefined ? '基准缺失' : `${value.toFixed(1)}%`
}

function ppText(change: AiCollabCard['yoyPp']): string {
  if (!change.computable || change.pp === null || change.pp === undefined) {
    return '无法计算'
  }
  return `${change.pp.toFixed(1)}pp`
}

/** 涨跌徽标配色：正=绿、负=暖色、无法计算=灰。 */
function badgeClass(rate: { computable: boolean; percent: number | null } | null | undefined): string {
  if (!rate || !rate.computable || rate.percent === null || rate.percent === undefined) {
    return 'bg-[#f2f4f7] text-[#8b99a8]'
  }
  return rate.percent < 0 ? 'bg-[#fdf0ec] text-[#a65a37]' : 'bg-[#edf9f4] text-[#14835c]'
}

/** 负增长时把上升箭头旋转为下降指向。 */
function arrowClass(rate: { computable: boolean; percent: number | null } | null | undefined): string {
  return rate?.computable && rate.percent !== null && rate.percent < 0 ? 'rotate-90' : ''
}

/** 微折线：按数据点数量自适应，季度按天/年度按月由后端数据决定（v2.12）。 */
function sparkline(points: TrendPoint[]): string {
  if (points.length === 0) {
    return ''
  }
  const max = Math.max(...points.map((point) => point.count), 1)
  const step = points.length > 1 ? 100 / (points.length - 1) : 0
  return points
    .map((point, index) => {
      const x = (index * step).toFixed(1)
      const y = (32 - (point.count / max) * 28).toFixed(1)
      return `${x},${y}`
    })
    .join(' ')
}

function barHeight(point: TrendPoint, points: TrendPoint[]): string {
  const max = Math.max(...points.map((item) => item.count), 1)
  return `${Math.max((point.count / max) * 100, 2)}%`
}

const jobTrendPoints = computed(() => sparkline(props.cards?.jobDemand.trend ?? []))
const jobTrendArea = computed(() =>
  jobTrendPoints.value ? `${jobTrendPoints.value} 100,32 0,32` : ''
)
const skillHeatPoints = computed(() => props.cards?.skillHeat.monthlyTrend ?? [])
const SKILL_BAR_COLORS = ['#e7e9ff', '#d9ddff', '#cdd2ff', '#b9c1fa', '#a8b2f5', '#8e9be9', '#6d7bd9']

/** AI 协同岗位数 = 岗位需求总量 × AI 协同占比（与原型“44,642 个岗位”同口径）。 */
const aiCollabJobs = computed(() => {
  const total = props.cards?.jobDemand.totalJobs
  const ratio = props.cards?.aiCollab.totalRatioPercent
  if (!total || ratio === null || ratio === undefined) {
    return null
  }
  return Math.round((total * ratio) / 100)
})
/** 去重标签数低于该阈值时，紧缺数仅供参考，显式提示样本不足。 */
const SHORTAGE_SAMPLE_THRESHOLD = 10

const shortageText = computed(() => {
  const heat = props.cards?.skillHeat
  if (!heat || heat.shortageCount === null || heat.shortageCount === undefined) {
    return '无法计算'
  }
  return heat.distinctTagCount < SHORTAGE_SAMPLE_THRESHOLD
    ? `样本不足（${heat.shortageCount}）`
    : `${heat.shortageCount} 项`
})
const hasSkillHeatData = computed(() => {
  const heat = props.cards?.skillHeat
  return heat !== undefined && heat !== null
    && (heat.distinctTagCount > 0 || heat.monthlyTrend.some((point) => point.count > 0))
})
</script>

<template>
  <section class="stat-cards" data-testid="stat-cards">
    <p v-if="loading" class="py-6 text-center text-[12px] text-[#7b8b9c]" data-testid="stat-cards-loading">加载中…</p>
    <p v-else-if="empty || !cards" class="py-6 text-center text-[12px] text-[#7b8b9c]" data-testid="stat-cards-empty">暂无数据</p>
    <div v-else class="grid grid-cols-2 gap-3.5 xl:grid-cols-4">
      <article
        class="relative overflow-hidden rounded-md border border-[#dce5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)]"
        data-testid="stat-card-job-demand"
      >
        <div class="flex items-start justify-between">
          <div>
            <div class="text-[11px] font-medium text-[#677b8f]">岗位需求总量</div>
            <div class="num mt-2 flex items-baseline gap-1.5">
              <span class="text-[28px] font-semibold tracking-tight text-[#122d49]" data-testid="job-demand-total">
                {{ numberText(cards.jobDemand.totalJobs) }}
              </span>
              <span class="text-[11px] text-[#7a8b9d]">个</span>
            </div>
          </div>
          <div class="grid h-8 w-8 place-items-center rounded bg-[#edf6ff]">
            <svg class="ic text-[18px] text-[#1b6da8]" aria-hidden="true"><use href="#i-case-minimalistic-bold-duotone" /></svg>
          </div>
        </div>
        <div class="mt-3 flex items-center gap-2">
          <span class="flex items-center gap-0.5 rounded-sm px-1.5 py-0.5 text-[10px] font-medium" :class="badgeClass(cards.jobDemand.yoy)">
            <svg class="ic text-[11px]" :class="arrowClass(cards.jobDemand.yoy)" aria-hidden="true"><use href="#i-arrow-right-up-linear" /></svg>
            <span data-testid="job-demand-yoy">{{ rateText(cards.jobDemand.yoy) }}</span>
          </span>
          <span class="text-[10px] text-[#8a98a7]">同比</span>
          <span class="text-[10px] text-[#a1acb8]">·</span>
          <span class="text-[10px] text-[#6a7c8f]">
            环比 <span data-testid="job-demand-pop">{{ rateText(cards.jobDemand.periodOverPeriod) }}</span>
          </span>
        </div>
        <div class="mt-3 h-7 w-full">
          <svg
            data-testid="job-demand-trend"
            class="h-full w-full"
            viewBox="0 0 100 32"
            preserveAspectRatio="none"
            aria-hidden="true"
          >
            <polygon v-if="jobTrendArea" :points="jobTrendArea" fill="#2d7fba" opacity="0.07" />
            <polyline :points="jobTrendPoints" fill="none" stroke="#2d7fba" stroke-width="1.6" />
          </svg>
        </div>
      </article>

      <article
        class="relative overflow-hidden rounded-md border border-[#dce5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)]"
        data-testid="stat-card-skill-heat"
      >
        <div class="flex items-start justify-between">
          <div>
            <div class="text-[11px] font-medium text-[#677b8f]">技能标签热度</div>
            <div class="num mt-2 flex items-baseline gap-1.5">
              <span class="text-[28px] font-semibold tracking-tight text-[#122d49]" data-testid="skill-heat-distinct">
                {{ numberText(cards.skillHeat.distinctTagCount) }}
              </span>
              <span class="text-[11px] text-[#7a8b9d]">项</span>
            </div>
          </div>
          <div class="grid h-8 w-8 place-items-center rounded bg-[#f1f0ff]">
            <svg class="ic text-[18px] text-[#5a63b9]" aria-hidden="true"><use href="#i-medal-ribbons-star-bold-duotone" /></svg>
          </div>
        </div>
        <p v-if="cards.skillHeat.labelingInProgress" class="mt-3 text-[10px] text-[#7b8b9c]" data-testid="skill-heat-labeling">
          标注进行中
        </p>
        <template v-else>
          <div class="mt-3 flex items-center gap-2 text-[10px]">
            <span class="flex items-center gap-0.5 rounded-sm bg-[#edf9f4] px-1.5 py-0.5 font-medium text-[#14835c]">
              <svg class="ic text-[11px]" aria-hidden="true"><use href="#i-arrow-right-up-linear" /></svg>
              <span data-testid="skill-heat-new">{{ numberText(cards.skillHeat.newTagCount) }}</span> 项
            </span>
            <span class="text-[#8a98a7]">本期新增</span>
            <span class="text-[#a1acb8]">·</span>
            <span class="text-[#6a7c8f]">
              紧缺 <span data-testid="skill-heat-shortage">{{ shortageText }}</span>
            </span>
          </div>
          <div v-if="hasSkillHeatData" class="mt-3 flex h-7 items-end gap-1">
            <span
              v-for="(point, index) in skillHeatPoints"
              :key="point.label"
              data-testid="skill-heat-bar"
              class="flex-1 rounded-sm"
              :style="{ height: barHeight(point, skillHeatPoints), backgroundColor: SKILL_BAR_COLORS[index % SKILL_BAR_COLORS.length] }"
              :title="`${point.label}：${point.count}`"
            ></span>
          </div>
          <p v-else class="mt-3 text-[10px] text-[#7b8b9c]" data-testid="skill-heat-empty">暂无数据</p>
        </template>
      </article>

      <article
        class="relative overflow-hidden rounded-md border border-[#dce5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)]"
        data-testid="stat-card-ai-collab"
      >
        <div class="flex items-start justify-between">
          <div>
            <div class="text-[11px] font-medium text-[#677b8f]">AI 协同岗位占比</div>
            <div class="num mt-2 flex items-baseline gap-1.5">
              <span class="text-[28px] font-semibold tracking-tight text-[#122d49]" data-testid="ai-collab-total">
                {{ percentText(cards.aiCollab.totalRatioPercent) }}<span
                  v-if="cards.aiCollab.totalRatioPercent !== null"
                  class="ml-1 text-[11px] font-normal text-[#7a8b9d]"
                >%</span>
              </span>
            </div>
          </div>
          <div class="grid h-8 w-8 place-items-center rounded bg-[#edf9f6]">
            <svg class="ic text-[18px] text-[#1a8a77]" aria-hidden="true"><use href="#i-cpu-bolt-bold-duotone" /></svg>
          </div>
        </div>
        <p v-if="cards.aiCollab.labelingInProgress" class="mt-3 text-[10px] text-[#7b8b9c]" data-testid="ai-collab-labeling">
          标注进行中
        </p>
        <template v-else>
          <div class="mt-3 flex items-center gap-2 text-[10px]">
            <span
              class="flex items-center gap-0.5 rounded-sm px-1.5 py-0.5 font-medium"
              :class="ppBadgeClass(cards.aiCollab.yoyPp)"
            >
              <svg
                class="ic text-[11px]"
                :class="cards.aiCollab.yoyPp.computable && (cards.aiCollab.yoyPp.pp ?? 0) < 0 ? 'rotate-90' : ''"
                aria-hidden="true"
              ><use href="#i-arrow-right-up-linear" /></svg>
              <span data-testid="ai-collab-yoy">{{ ppText(cards.aiCollab.yoyPp) }}</span>
            </span>
            <span class="text-[#8a98a7]">较去年同期</span>
          </div>
          <div class="mt-3 flex items-center gap-2">
            <div class="h-1.5 flex-1 overflow-hidden rounded-full bg-[#edf2f6]">
              <div
                class="h-full rounded-full bg-[#1f8d7a]"
                :style="{ width: `${Math.max(0, Math.min(100, cards.aiCollab.totalRatioPercent ?? 0))}%` }"
              ></div>
            </div>
            <span class="num text-[10px] font-medium text-[#417364]" data-testid="ai-collab-jobs">
              {{ aiCollabJobs === null ? '—' : `${numberText(aiCollabJobs)} 个岗位` }}
            </span>
          </div>
        </template>
      </article>

      <article
        class="relative overflow-hidden rounded-md border border-[#dce5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)]"
        data-testid="stat-card-enterprise-coverage"
      >
        <div class="flex items-start justify-between">
          <div>
            <div class="text-[11px] font-medium text-[#677b8f]">数据覆盖企业</div>
            <div class="num mt-2 flex items-baseline gap-1.5">
              <span class="text-[28px] font-semibold tracking-tight text-[#122d49]" data-testid="coverage-companies">
                {{ numberText(cards.enterpriseCoverage.companyCount) }}
              </span>
              <span class="text-[11px] text-[#7a8b9d]">家</span>
            </div>
          </div>
          <div class="grid h-8 w-8 place-items-center rounded bg-[#fff8e9]">
            <svg class="ic text-[18px] text-[#ad7a13]" aria-hidden="true"><use href="#i-buildings-2-bold-duotone" /></svg>
          </div>
        </div>
        <div class="mt-3 flex items-center gap-2 text-[10px]">
          <span class="flex items-center gap-0.5 rounded-sm bg-[#edf9f4] px-1.5 py-0.5 font-medium text-[#14835c]">
            <svg class="ic text-[11px]" aria-hidden="true"><use href="#i-add-circle-linear" /></svg>
            <span data-testid="coverage-new">{{ numberText(cards.enterpriseCoverage.newCompanyCount) }}</span> 家
          </span>
          <span class="text-[#8a98a7]">本期新增</span>
        </div>
        <div class="mt-3 flex items-center gap-2 text-[10px] text-[#6e8093]">
          <div class="flex -space-x-1.5">
            <span class="grid h-5 w-5 place-items-center rounded-full border border-white bg-[#dbeafe] text-[8px] text-[#205b8e]">软</span>
            <span class="grid h-5 w-5 place-items-center rounded-full border border-white bg-[#dcfce7] text-[8px] text-[#237451]">数</span>
            <span class="grid h-5 w-5 place-items-center rounded-full border border-white bg-[#fef3c7] text-[8px] text-[#946312]">智</span>
            <span class="grid h-5 w-5 place-items-center rounded-full border border-white bg-[#ede9fe] text-[8px] text-[#5d4ea0]">云</span>
          </div>
          <span>
            覆盖 <span data-testid="coverage-cities">{{ numberText(cards.enterpriseCoverage.cityCount) }}</span> 城 ·
            <template v-if="cards.enterpriseCoverage.targetCoveragePercent !== null">
              <span data-testid="coverage-percent">{{ coverageText(cards.enterpriseCoverage.targetCoveragePercent) }}</span> 目标企业
            </template>
            <span v-else data-testid="coverage-percent">{{ coverageText(cards.enterpriseCoverage.targetCoveragePercent) }}</span>
          </span>
        </div>
      </article>
    </div>
  </section>
</template>
