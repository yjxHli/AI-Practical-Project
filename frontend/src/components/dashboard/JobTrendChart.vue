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
  subtitle?: string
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

/** 坐标与原型一致：绘图区 x=58~796、y=26~202，季度/年度粒度由后端数据决定。 */
const PLOT_LEFT = 58
const PLOT_RIGHT = 796
const PLOT_TOP = 26
const PLOT_BOTTOM = 202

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
      cx: PLOT_LEFT + (index / Math.max(pointCount - 1, 1)) * (PLOT_RIGHT - PLOT_LEFT),
      cy: point.count === null
        ? PLOT_BOTTOM
        : PLOT_BOTTOM - (point.count / maxCount) * (PLOT_BOTTOM - PLOT_TOP)
    }))
  }))
})

/**
 * X 轴标签对齐原型运行时：月份一律显示 YY/MM（如 25/10、26/01）；
 * 年度标签补“年”，预测年份追加“（预计）”。
 */
function axisLabel(point: JobTrendPoint): string {
  const monthly = /^(\d{4})-(\d{2})$/.exec(point.label)
  if (monthly) {
    return `${monthly[1].slice(2)}/${monthly[2]}`
  }
  if (/^\d{4}$/.test(point.label)) {
    return `${point.label} 年${point.predicted ? '（预计）' : ''}`
  }
  return point.label
}

/** 提示框标题与横轴同一格式。 */
function tooltipLabel(point: JobTrendPoint | null): string {
  if (!point) {
    return ''
  }
  const monthly = /^(\d{4})-(\d{2})$/.exec(point.label)
  if (monthly) {
    return `${monthly[1].slice(2)}/${monthly[2]}`
  }
  return /^\d{4}$/.test(point.label) ? `${point.label} 年` : point.label
}

/** X 轴标签取最长序列（各序列共享月份/年份标签）。 */
const xLabels = computed(() => {
  const series = chart.value[0]
  return series
    ? series.points.map((point) => ({
      key: point.label,
      label: axisLabel(point),
      cx: point.cx
    }))
    : []
})

/** Y 轴刻度：按当前视图最大值四等分，单位 k（与原型一致）。 */
const yTicks = computed(() => {
  const max = Math.max(
    ...(props.trend?.series ?? []).flatMap((series) => series.points.map((point) => point.count ?? 0)),
    1
  )
  const tickValue = (ratio: number): string => {
    const value = max * ratio
    return value >= 1000 ? `${Math.round(value / 1000)}k` : String(Math.round(value))
  }
  return [
    { y: 26, text: tickValue(1) },
    { y: 70, text: tickValue(0.75) },
    { y: 114, text: tickValue(0.5) },
    { y: 158, text: tickValue(0.25) },
    { y: 202, text: '0' }
  ]
})

/** 主序列面积填充（原型仅对第一条线做浅色渐变面积）。 */
const primaryArea = computed(() => {
  const series = chart.value[0]
  if (!series) {
    return ''
  }
  const points = series.points.filter((point) => point.available && point.count !== null)
  if (points.length === 0) {
    return ''
  }
  const last = points[points.length - 1]
  const first = points[0]
  return `${points.map((point) => `${point.cx},${point.cy}`).join(' ')} ${last.cx},${PLOT_BOTTOM} ${first.cx},${PLOT_BOTTOM}`
})

/** 仅主序列最近 4 个点绘制圆点（与原型一致）。 */
function showMarker(seriesIndex: number, index: number, points: JobTrendPoint[]): boolean {
  return seriesIndex === 0 && index >= points.length - 4
}

/** 折线宽度：主序列 2.2、次序列 2、虚线序列 1.7（对齐原型）。 */
function seriesStrokeWidth(code: string): number {
  if (code === 'SOFTWARE_RD') {
    return 2.2
  }
  return code === 'TEST_OPS' ? 1.7 : 2
}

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

/** 千分位格式（对齐原型 10,809 一类数值）。 */
function numberText(value: number): string {
  return value.toLocaleString('zh-CN')
}

function newJobsText(point: JobTrendPoint | null): string {
  if (!point || point.newJobs === null) {
    return '无法计算'
  }
  return `${point.newJobs >= 0 ? '+' : ''}${numberText(point.newJobs)}`
}

function rateText(rate: JobTrendPoint['periodOverPeriod'] | null | undefined): string {
  if (!rate || !rate.computable || rate.percent === null || rate.percent === undefined) {
    return '无法计算'
  }
  return `${rate.percent.toFixed(1)}%`
}

/** 汇总条同比文案与颜色：与原型一致，正增长带“+”，负增长用暖色。 */
function yoyText(rate: JobTrendPoint['periodOverPeriod'] | null | undefined): string {
  if (!rate || !rate.computable || rate.percent === null || rate.percent === undefined) {
    return '无法计算'
  }
  return `${rate.percent > 0 ? '+' : ''}${rate.percent.toFixed(1)}%`
}

function yoyClass(rate: JobTrendPoint['periodOverPeriod'] | null | undefined): string {
  if (!rate || !rate.computable || rate.percent === null || rate.percent === undefined) {
    return 'text-[#8b99a8]'
  }
  return rate.percent < 0 ? 'text-[#a5683f]' : 'text-[#14835c]'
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
            <p class="mt-0.5 text-[10px] text-[#8b9aa9]" data-testid="job-trend-scope">{{ subtitle ?? trend.dataScopeLabel }}</p>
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
        <svg class="h-[252px] w-full" viewBox="0 0 820 252" role="img" aria-label="岗位需求趋势">
          <defs>
            <linearGradient id="trendAreaBlue" x1="0" x2="0" y1="0" y2="1">
              <stop offset="0%" stop-color="#1f68a5" stop-opacity="0.16" />
              <stop offset="100%" stop-color="#1f68a5" stop-opacity="0" />
            </linearGradient>
          </defs>
          <g stroke="#e8eef4" stroke-width="1">
            <line v-for="y in [26, 70, 114, 158, 202]" :key="y" x1="58" x2="796" :y1="y" :y2="y" />
          </g>
          <g fill="#8999a9" font-size="9.5" text-anchor="end">
            <text v-for="tick in yTicks" :key="tick.y" x="47" :y="tick.y + 3">{{ tick.text }}</text>
          </g>
          <g fill="#8494a5" font-size="9" text-anchor="middle">
            <text v-for="label in xLabels" :key="label.key" :x="label.cx" y="229">{{ label.label }}</text>
          </g>
          <polygon v-if="primaryArea" :points="primaryArea" fill="url(#trendAreaBlue)" />
          <g v-for="(series, seriesIndex) in chart" :key="series.jobFamily">
            <polyline
              data-testid="job-trend-series"
              :points="seriesPoints(series)"
              fill="none"
              :stroke="familyColor(series.jobFamily)"
              :stroke-width="seriesStrokeWidth(series.jobFamily)"
              stroke-linecap="round"
              stroke-linejoin="round"
              :stroke-dasharray="series.jobFamily === 'TEST_OPS' ? '5 4' : undefined"
            />
            <template v-for="(point, pointIndex) in series.points" :key="`${series.jobFamily}-${point.label}`">
              <circle
                v-if="point.available && point.count !== null && showMarker(seriesIndex, pointIndex, series.points)"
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
                v-else-if="!point.available"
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
          class="absolute right-4 top-4 rounded bg-[#0e3f69] px-2.5 py-1.5"
          data-testid="job-trend-tooltip"
        >
          <div class="flex items-center gap-1 text-[8.5px] text-[#cde5f8]">
            <strong data-testid="job-trend-tooltip-label">{{ tooltipLabel(tooltipPoint) }}</strong>
            <span>新增岗位</span>
          </div>
          <div class="num mt-0.5 flex items-center gap-1 text-[10px] font-semibold text-white">
            <span data-testid="job-trend-tooltip-new">{{ newJobsText(tooltipPoint) }}</span>
            <span class="font-normal text-[#cde5f8]">·</span>
            <span class="font-normal text-[#cde5f8]">环比</span>
            <span data-testid="job-trend-tooltip-pop">{{ rateText(tooltipPoint.periodOverPeriod) }}</span>
          </div>
          <div v-if="noteText(tooltipPoint)" class="mt-0.5 text-[8.5px] text-[#cde5f8]" data-testid="job-trend-tooltip-note">
            {{ noteText(tooltipPoint) }}
          </div>
        </div>
      </div>

      <footer
        class="mx-1 mb-2 mt-1 grid divide-x divide-[#e7edf4] rounded bg-[#f8fafc] py-2.5"
        :style="{ gridTemplateColumns: `repeat(${Math.max(trend.summaries.length, 1)}, minmax(0, 1fr))` }"
      >
        <div v-for="summary in trend.summaries" :key="summary.jobFamily" class="px-3" data-testid="job-trend-summary">
          <div class="text-[10px] text-[#8493a3]">{{ familyLabel(summary.jobFamily) }}岗位</div>
          <div class="mt-1 flex items-baseline gap-2">
            <span class="num text-[14px] font-semibold text-[#173650]" data-testid="job-trend-summary-total">
              {{ numberText(summary.total) }}
            </span>
            <span
              class="text-[10px]"
              :class="yoyClass(summary.yoy)"
              data-testid="job-trend-summary-yoy"
            >
              {{ yoyText(summary.yoy) }}
            </span>
          </div>
        </div>
      </footer>
    </div>
  </section>
</template>
