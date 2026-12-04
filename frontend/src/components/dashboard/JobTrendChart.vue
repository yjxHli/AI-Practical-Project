<script setup lang="ts">
import { computed, ref } from 'vue'
import type { JobTrend, JobTrendPoint } from '../../api/dashboard'

/**
 * 岗位需求趋势图：3 岗位族多折线，折线值为月度有效职位数（存量）。
 * 视觉对齐 prototype.html「岗位需求趋势」卡；悬浮/最近数据点展示对比与环比。
 * Implements: spec.md#REQ-29、REQ-11、AC-35；plan.md#3.1 /dashboard 趋势图。
 */

const props = defineProps<{
  trend?: JobTrend | null
  loading?: boolean
  empty?: boolean
}>()

interface ChartPoint extends JobTrendPoint {
  cx: number
  cy: number
}

interface ChartSeries {
  jobFamily: string
  points: ChartPoint[]
}

const FAMILY_LABELS: Record<string, string> = {
  SOFTWARE_RD: '软件研发',
  DATA_AI: '数据与 AI',
  TEST_OPS: '测试运维',
  PRODUCT_DESIGN: '产品设计'
}

const FAMILY_COLORS: Record<string, string> = {
  SOFTWARE_RD: '#1e67a3',
  DATA_AI: '#24a08b',
  TEST_OPS: '#92a2b4',
  PRODUCT_DESIGN: '#b58438'
}

const activePoint = ref<JobTrendPoint | null>(null)

function latestPoint(): JobTrendPoint | null {
  const series = props.trend?.series ?? []
  if (series.length === 0) {
    return null
  }
  const points = series[series.length - 1].points
  return points.length === 0 ? null : points[points.length - 1]
}

const tooltipPoint = computed(() => activePoint.value ?? latestPoint())
const hasPredicted = computed(() =>
  (props.trend?.series ?? []).some((series) => series.points.some((point) => point.predicted))
)

/** 坐标按全部折线点的最大下标与最大存量归一，季度/年度粒度由后端数据决定。 */
const chart = computed<ChartSeries[]>(() => {
  const series = props.trend?.series ?? []
  const pointCount = Math.max(...series.map((item) => item.points.length), 1)
  const maxCount = Math.max(
    ...series.flatMap((item) => item.points.map((point) => point.count ?? 0)),
    1
  )
  return series.map((item) => ({
    jobFamily: item.jobFamily,
    points: item.points.map((point, index) => ({
      ...point,
      cx: 20 + (index / Math.max(pointCount - 1, 1)) * 560,
      cy: point.count === null ? 200 : 200 - (point.count / maxCount) * 170
    }))
  }))
})

function seriesPoints(series: ChartSeries): string {
  return series.points
    .filter((point) => point.available && point.count !== null)
    .map((point) => `${point.cx},${point.cy}`)
    .join(' ')
}

function familyColor(code: string): string {
  return FAMILY_COLORS[code] ?? '#1e67a3'
}

function selectPoint(point: JobTrendPoint): void {
  activePoint.value = point
}

function countText(point: JobTrendPoint | null): string {
  if (!point || !point.available || point.count === null) {
    return '数据不足'
  }
  return String(point.count)
}

function newJobsText(point: JobTrendPoint | null): string {
  if (!point || point.newJobs === null) {
    return '无法计算'
  }
  return `${point.newJobs >= 0 ? '+' : ''}${point.newJobs}`
}

function rateText(rate: JobTrendPoint['periodOverPeriod'] | null | undefined): string {
  if (!rate || !rate.computable || rate.percent === null || rate.percent === undefined) {
    return '无法计算'
  }
  return `${rate.percent.toFixed(1)}%`
}

function noteText(point: JobTrendPoint | null): string {
  if (!point) {
    return ''
  }
  if (point.predicted) {
    return point.available ? 'AI 推断' : 'AI 推断失败，数据不足'
  }
  return point.available ? '' : '数据不足'
}

function familyLabel(code: string): string {
  return FAMILY_LABELS[code] ?? code
}
</script>

<template>
  <section class="rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)]">
    <p v-if="loading" class="py-6 text-center text-[12px] text-[#7b8b9c]" data-testid="job-trend-loading">加载中…</p>
    <p v-else-if="empty || !trend" class="py-6 text-center text-[12px] text-[#7b8b9c]" data-testid="job-trend-empty">暂无数据</p>
    <div v-else data-testid="job-trend-chart">
      <div class="flex flex-wrap items-center justify-between gap-3 border-b border-[#edf2f7] px-4 py-3.5">
        <div class="flex items-center gap-2.5">
          <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
          <div>
            <h3 class="text-[13px] font-semibold text-[#17344f]">岗位需求趋势</h3>
            <p class="mt-0.5 text-[10px] text-[#8b9aa9]" data-testid="job-trend-scope">{{ trend.dataScopeLabel }}</p>
          </div>
          <span
            v-if="hasPredicted"
            class="rounded-sm border border-[#cfe1f3] bg-[#f4f9ff] px-1.5 py-0.5 text-[9px] text-[#1d67a7]"
            data-testid="job-trend-predicted"
          >
            含 AI 推断年份
          </span>
        </div>
        <div class="flex items-center gap-3">
          <div class="flex items-center gap-3 text-[10px] text-[#6b7e91]">
            <span v-for="summary in trend.summaries" :key="summary.jobFamily" class="flex items-center gap-1">
              <span
                class="h-1.5 w-1.5 rounded-full"
                :style="{ background: familyColor(summary.jobFamily) }"
              ></span>
              {{ familyLabel(summary.jobFamily) }}
            </span>
          </div>
          <slot name="toolbar" />
        </div>
      </div>

      <div class="relative px-3 pb-2 pt-3">
        <svg class="h-[252px] w-full" viewBox="0 0 600 220" role="img" aria-label="岗位需求趋势">
          <g stroke="#e8eef4" stroke-width="1">
            <line v-for="y in [26, 70, 114, 158, 202]" :key="y" x1="20" x2="580" :y1="y" :y2="y" />
          </g>
          <g v-for="series in chart" :key="series.jobFamily">
            <polyline
              data-testid="job-trend-series"
              :points="seriesPoints(series)"
              fill="none"
              :stroke="familyColor(series.jobFamily)"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
              :stroke-dasharray="series.jobFamily === 'TEST_OPS' ? '5 4' : undefined"
            />
            <template v-for="point in series.points" :key="`${series.jobFamily}-${point.label}`">
              <circle
                v-if="point.available && point.count !== null"
                data-testid="job-trend-point"
                :cx="point.cx"
                :cy="point.cy"
                r="3.3"
                fill="#ffffff"
                :stroke="familyColor(series.jobFamily)"
                stroke-width="1.8"
                @mouseenter="selectPoint(point)"
              />
              <text
                v-else
                data-testid="job-trend-unavailable"
                :x="point.cx"
                :y="point.cy"
                text-anchor="middle"
                fill="#a1acb8"
                font-size="8"
              >
                无数据
              </text>
            </template>
          </g>
        </svg>

        <div
          v-if="tooltipPoint"
          class="absolute right-4 top-4 rounded bg-[#0e3f69] px-2.5 py-1.5 text-[9px] text-[#cde5f8]"
          data-testid="job-trend-tooltip"
        >
          <div class="flex items-center gap-2">
            <strong data-testid="job-trend-tooltip-label">{{ tooltipPoint.label }}</strong>
            <span class="num text-[11px] font-semibold text-white" data-testid="job-trend-tooltip-count">
              {{ countText(tooltipPoint) }}
            </span>
          </div>
          <div class="mt-0.5 flex items-center gap-2">
            <span data-testid="job-trend-tooltip-new">新增 {{ newJobsText(tooltipPoint) }}</span>
            <span data-testid="job-trend-tooltip-pop">环比 {{ rateText(tooltipPoint.periodOverPeriod) }}</span>
          </div>
          <span v-if="noteText(tooltipPoint)" data-testid="job-trend-tooltip-note">{{ noteText(tooltipPoint) }}</span>
        </div>
      </div>

      <footer class="mx-1 mb-2 mt-1 grid grid-cols-3 divide-x divide-[#e7edf4] rounded bg-[#f8fafc] py-2.5">
        <div v-for="summary in trend.summaries" :key="summary.jobFamily" class="px-3" data-testid="job-trend-summary">
          <div class="text-[10px] text-[#8493a3]">{{ familyLabel(summary.jobFamily) }}岗位</div>
          <div class="mt-1 flex items-baseline gap-2">
            <span class="num text-[14px] font-semibold text-[#173650]" data-testid="job-trend-summary-total">
              {{ summary.total }}
            </span>
            <span class="text-[10px] text-[#14835c]">
              同比 <span data-testid="job-trend-summary-yoy">{{ rateText(summary.yoy) }}</span>
            </span>
          </div>
        </div>
      </footer>
    </div>
  </section>
</template>
