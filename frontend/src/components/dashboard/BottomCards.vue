<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { downloadDataQualityReport, type BottomCardsData, type ChangeRate, type DashboardFilter, type JobDetail, type PageResult, type RegionCity } from '../../api/dashboard'
import { ApiError } from '../../types/api'

/**
 * 看板底部模块：技能热度排行、区域岗位需求对比、岗位需求明细、数据覆盖与质量。
 * 根节点 display:contents，四个卡片作为看板 12 栅格的直接子项参与布局（对齐原型）。
 * Implements: spec.md#REQ-32/33/35/36、AC-37、AC-38、AC-40、AC-96、AC-97。
 */

const props = defineProps<{
  data?: BottomCardsData | null
  filter: DashboardFilter
  loading?: boolean
  empty?: boolean
  /** 岗位需求明细当前页数据；缺省回落到底部聚合数据（首屏）。 */
  jobDetails?: PageResult<JobDetail> | null
  jobPage?: number
  jobPageCount?: number
  jobLoading?: boolean
  jobError?: unknown
}>()

const emit = defineEmits<{ (event: 'job-page-change', page: number): void }>()

const JOB_DETAIL_PAGE_SIZE = 5
const jobDetailsView = computed<PageResult<JobDetail>>(() =>
  props.jobDetails ?? props.data?.jobDetails ?? { records: [], total: 0 }
)
const jobPageValue = computed(() => props.jobPage ?? 1)
const jobPageCountValue = computed(() =>
  props.jobPageCount ?? Math.max(1, Math.ceil(jobDetailsView.value.total / JOB_DETAIL_PAGE_SIZE))
)

function rateText(rate: ChangeRate | null | undefined): string {
  if (!rate || !rate.computable || rate.percent === null || rate.percent === undefined) {
    return '无法计算'
  }
  return `${rate.percent.toFixed(1)}%`
}

/** 千分位格式（原型数值均带千分位）。 */
function numberText(value: number): string {
  return value.toLocaleString('zh-CN')
}

/** 同比颜色：正=绿、负=暖色、无法计算=灰（对齐原型明细表）。 */
function yoyClass(rate: ChangeRate | null | undefined): string {
  if (!rate || !rate.computable || rate.percent === null || rate.percent === undefined) {
    return 'text-[#8b99a8]'
  }
  return rate.percent < 0 ? 'text-[#a5683f]' : 'text-[#16815b]'
}

function scoreText(score: number | null | undefined): string {
  return score === null || score === undefined ? '无法计算' : `${score.toFixed(1)}%`
}

function ratioText(): string {
  const ratio = props.data?.regionComparison.maxMinRatio
  return ratio === null || ratio === undefined ? '极差无法计算' : `极差 ${ratio.toFixed(1)} 倍`
}

function barWidth(city: RegionCity): string {
  const cities = props.data?.regionComparison.cities ?? []
  const max = Math.max(...cities.map((item) => item.jobCount), 1)
  return `${Math.max((city.jobCount / max) * 100, 2)}%`
}

/** 区域条形按排名取不同蓝色（对齐原型 6 条渐变色）。 */
const REGION_BAR_COLORS = ['#155d94', '#2d73a8', '#4a88b7', '#2782bd', '#6d9bc0', '#89acc7']

/** 数据源覆盖条形配色（对齐原型四条不同蓝/青）。 */
const QUALITY_BAR_COLORS = ['#1e67a3', '#2d7fb4', '#4193bd', '#4ca394']

/** 技能涨幅：无历史基数时显式“无法计算”，不显示 0%。 */
function growthText(value: number | null | undefined): string {
  if (value === null || value === undefined) {
    return '无法计算'
  }
  return `${value > 0 ? '+' : ''}${value.toFixed(1)}%`
}

/** 数据源覆盖条形：按记录数最大值归一。 */
function channelBarWidth(recordCount: number): string {
  const channels = props.data?.dataQuality.channels ?? []
  const max = Math.max(...channels.map((item) => item.recordCount), 1)
  return `${Math.max((recordCount / max) * 100, 2)}%`
}

const IMPORT_STATUS_LABELS: Record<string, string> = {
  PENDING: '待处理',
  ANALYZING: '分析中',
  COMPLETED: '已完成',
  FAILED: '失败',
  PROCESSED: '已处理'
}

function importStatusLabel(status: string): string {
  return IMPORT_STATUS_LABELS[status] ?? status
}

function analysisLink(extra: Record<string, string>): {
  name: string
  query: Record<string, string>
} {
  const query: Record<string, string> = {
    periodType: props.filter.periodType,
    periodValue: props.filter.periodValue,
    ...extra
  }
  if (props.filter.region) {
    query.region = props.filter.region
  }
  if (props.filter.industry) {
    query.industry = props.filter.industry
  }
  if (props.filter.jobFamily) {
    query.jobFamily = props.filter.jobFamily
  }
  return { name: 'analysis', query }
}

const skillItems = computed(() => (props.data?.skillRanking.items ?? []).slice(0, 8))

/** 技能排行条形渐变色（对齐原型 8 条不同蓝色/青色）。 */
const SKILL_BAR_COLORS = [
  '#175f97', '#1c6aa2', '#2677ac', '#3484b6',
  '#1d907e', '#6f8ca5', '#5c89a9', '#8099ae'
]

/** 数据质量报告下载：链接不带 JWT，改为带鉴权的 blob 下载（AC-38）。 */
const qualityDownloading = ref(false)
const qualityDownloadError = ref('')

async function onDownloadQualityReport(): Promise<void> {
  if (qualityDownloading.value) {
    return
  }
  qualityDownloading.value = true
  qualityDownloadError.value = ''
  try {
    const blob = await downloadDataQualityReport()
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `data-quality-report-${new Date().toISOString().slice(0, 10)}.csv`
    document.body.appendChild(link)
    link.click()
    link.remove()
    URL.revokeObjectURL(url)
  } catch (error) {
    qualityDownloadError.value = error instanceof ApiError ? error.message : '下载失败，请稍后重试'
  } finally {
    qualityDownloading.value = false
  }
}
</script>

<template>
  <section class="contents">
    <p v-if="loading" class="col-span-12 py-6 text-center text-[12px] text-[#7b8b9c]" data-testid="bottom-cards-loading">
      加载中…
    </p>
    <p v-else-if="empty || !data" class="col-span-12 py-6 text-center text-[12px] text-[#7b8b9c]" data-testid="bottom-cards-empty">
      暂无数据
    </p>
    <template v-else>
      <article
        class="order-3 col-span-12 rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-4"
        data-testid="bottom-card-skill-ranking"
      >
        <div class="flex items-center justify-between border-b border-[#edf2f7] px-4 py-3.5">
          <div class="flex items-center gap-2.5">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">技能热度排行</h3>
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]">综合需求频次、薪资溢价与增长率</p>
            </div>
          </div>
          <RouterLink
            class="flex items-center gap-1 text-[10px] text-[#236b9f] hover:text-[#0e4774]"
            data-testid="skill-ranking-view-all"
            :to="analysisLink({ tab: 'skill-heat' })"
          >
            查看全部
            <svg class="ic text-[12px]" aria-hidden="true"><use href="#i-alt-arrow-right-linear" /></svg>
          </RouterLink>
        </div>
        <p v-if="skillItems.length === 0" class="px-4 py-3.5 text-[11px] text-[#7b8b9c]" data-testid="skill-ranking-empty">
          暂无技能热度数据
        </p>
        <div v-else class="space-y-2.5 px-4 py-3.5">
          <div v-for="(item, index) in skillItems" :key="item.tagId" data-testid="skill-ranking-item">
            <div class="flex items-center justify-between gap-2">
              <span class="truncate text-[11px] text-[#354f67]">
                <span class="num mr-1.5 text-[9px] text-[#9aa7b4]">{{ String(item.rank).padStart(2, '0') }}</span>
                {{ item.tagName }}
              </span>
              <span
                v-if="item.isNew"
                class="num shrink-0 rounded-sm bg-[#fff5e8] px-1 text-[9px] font-medium text-[#ad6713]"
                data-testid="skill-ranking-new"
              >
                新晋
              </span>
              <span
                v-else
                class="num shrink-0 text-[10px] font-medium"
                :class="(item.growthRatePercent ?? 0) >= 0 ? 'text-[#16825b]' : 'text-[#a65a37]'"
                data-testid="skill-ranking-growth"
              >
                {{ growthText(item.growthRatePercent) }}
              </span>
            </div>
            <div class="mt-1.5 flex items-center gap-2">
              <div class="h-1.5 flex-1 overflow-hidden rounded-full bg-[#edf2f6]">
                <div
                  class="h-full rounded-full"
                  :style="{ width: `${Math.max(item.heatScore, 2)}%`, backgroundColor: SKILL_BAR_COLORS[index % SKILL_BAR_COLORS.length] }"
                ></div>
              </div>
              <span class="num w-7 text-right text-[10px] font-semibold text-[#244864]">
                {{ item.heatScore.toFixed(1) }}
              </span>
            </div>
          </div>
        </div>
      </article>

      <article
        class="order-5 col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] lg:col-span-5"
        data-testid="bottom-card-region"
      >
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-2.5">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">区域岗位需求对比</h3>
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]">重点城市 · {{ filter.periodValue.replace('Q', ' Q') }} 有效职位数</p>
            </div>
          </div>
          <span class="rounded-sm border border-[#dbe7f2] bg-[#f8fbfe] px-2 py-1 text-[9px] text-[#5f7b92]">单位：个</span>
        </div>
        <div class="mt-4 space-y-3">
          <div
            v-for="(city, index) in data.regionComparison.cities"
            :key="city.city"
            data-testid="region-city"
            :class="city.local ? 'rounded-sm bg-[#f2f8fe] px-1 py-1' : ''"
          >
            <div class="flex items-center justify-between text-[10px]">
              <span
                class="flex items-center gap-1.5"
                :class="city.local ? 'font-medium text-[#165783]' : 'text-[#3f576d]'"
              >
                <span class="num text-[9px]" :class="city.local ? 'text-[#84a0b5]' : 'text-[#a0acb8]'">{{ String(index + 1).padStart(2, '0') }}</span>
                <RouterLink
                  data-testid="region-city-link"
                  class="hover:underline"
                  :to="analysisLink({ city: city.city })"
                >
                  {{ city.city }}
                </RouterLink>
                <span
                  v-if="city.local"
                  data-testid="region-local"
                  class="rounded-sm bg-[#dceefc] px-1 text-[8px] font-normal text-[#196496]"
                >
                  本地
                </span>
              </span>
              <span
                class="num"
                :class="city.local ? 'font-semibold text-[#165783]' : 'font-medium text-[#294d6a]'"
                data-testid="region-city-count"
              >{{ numberText(city.jobCount) }}</span>
            </div>
            <div class="mt-1.5 h-2 overflow-hidden rounded-sm" :class="city.local ? 'bg-[#dceaf4]' : 'bg-[#eef3f7]'">
              <div
                class="h-full rounded-sm"
                :style="{ width: barWidth(city), backgroundColor: REGION_BAR_COLORS[index % REGION_BAR_COLORS.length] }"
              ></div>
            </div>
          </div>
        </div>
        <div class="mt-3 flex items-center justify-between border-t border-[#eef2f6] pt-2.5 text-[9px] text-[#8b99a8]">
          <span data-testid="region-conclusion">{{ ratioText() }} · {{ data.regionComparison.coreCity }}为需求核心</span>
          <RouterLink class="text-[#236c9e] hover:underline" :to="analysisLink({})">城市下钻</RouterLink>
        </div>
      </article>

      <slot name="middle" />

      <article
        class="order-8 col-span-12 overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-8"
        data-testid="bottom-card-job-details"
      >
        <div class="flex items-center justify-between border-b border-[#edf2f7] px-4 py-3.5">
          <div class="flex items-center gap-2.5">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">岗位需求明细</h3>
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]">按岗位需求量排序 · 共 {{ jobDetailsView.total }} 个岗位 · 去重有效职位</p>
            </div>
          </div>
          <RouterLink
            class="flex items-center gap-1 rounded border border-[#d6e2ec] px-2.5 py-1.5 text-[10px] text-[#315c7f] hover:bg-[#f6f9fc]"
            :to="analysisLink({})"
          >
            进入岗位分析
            <svg class="ic text-[11px]" aria-hidden="true"><use href="#i-alt-arrow-right-linear" /></svg>
          </RouterLink>
        </div>
        <div class="overflow-x-auto">
          <table class="w-full min-w-[720px] border-collapse text-left">
            <thead>
              <tr class="bg-[#f7f9fb] text-[10px] text-[#718396]">
                <th class="px-4 py-2.5 font-medium">岗位名称</th>
                <th class="px-3 py-2.5 text-right font-medium">需求量</th>
                <th class="px-3 py-2.5 text-right font-medium">同比</th>
                <th class="px-4 py-2.5 font-medium">核心技能要求</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-[#edf2f6] text-[10.5px] text-[#43586c]">
              <tr v-for="job in jobDetailsView.records" :key="job.jobName" class="hover:bg-[#fafcfe]" data-testid="job-detail-row">
                <td class="px-4 py-2.5">
                  <div class="font-medium text-[#253f56]" data-testid="job-detail-name">{{ job.jobName }}</div>
                  <div class="mt-0.5 text-[9px] text-[#97a4b1]" data-testid="job-detail-family">{{ job.jobFamily }}</div>
                </td>
                <td class="num px-3 py-2.5 text-right font-semibold text-[#1d3b55]" data-testid="job-detail-count">
                  {{ numberText(job.demandCount) }}
                </td>
                <td
                  class="num px-3 py-2.5 text-right"
                  :class="yoyClass(job.yoy)"
                  data-testid="job-detail-yoy"
                >
                  {{ rateText(job.yoy) }}
                </td>
                <td class="px-4 py-2.5">
                  <div class="flex flex-wrap gap-1">
                    <span
                      v-for="skill in job.coreSkills"
                      :key="skill"
                      class="rounded-sm bg-[#eef5fb] px-1.5 py-0.5 text-[9px] text-[#34668a]"
                    >
                      {{ skill }}
                    </span>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <p
          v-if="jobError"
          class="border-t border-[#f3d9d4] bg-[#fff7f5] px-4 py-2 text-[9px] text-[#b91c1c]"
          data-testid="job-detail-error"
        >
          岗位明细加载失败，请稍后重试
        </p>
        <div class="flex items-center justify-between border-t border-[#edf2f7] px-4 py-2 text-[9px] text-[#93a1af]">
          <span data-testid="job-detail-page-text">
            第 {{ jobPageValue }} / {{ jobPageCountValue }} 页 · 共 {{ jobDetailsView.total }} 个岗位
            <template v-if="jobLoading"> · 加载中…</template>
          </span>
          <div class="flex items-center gap-1.5">
            <button
              class="rounded border border-[#cfdfea] px-2 py-1 text-[8px] text-[#2c6a91] hover:bg-[#f7fafc] disabled:cursor-not-allowed disabled:opacity-50"
              type="button"
              data-testid="job-detail-prev-page"
              :disabled="jobLoading || jobPageValue <= 1"
              @click="emit('job-page-change', jobPageValue - 1)"
            >
              上一页
            </button>
            <button
              class="rounded border border-[#cfdfea] px-2 py-1 text-[8px] text-[#2c6a91] hover:bg-[#f7fafc] disabled:cursor-not-allowed disabled:opacity-50"
              type="button"
              data-testid="job-detail-next-page"
              :disabled="jobLoading || jobPageValue >= jobPageCountValue"
              @click="emit('job-page-change', jobPageValue + 1)"
            >
              下一页
            </button>
          </div>
        </div>
      </article>

      <article
        class="order-9 col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-4"
        data-testid="bottom-card-data-quality"
      >
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-2.5">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">数据覆盖与质量</h3>
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]" data-testid="quality-subtitle">{{ data.dataQuality.subtitle }}</p>
            </div>
          </div>
          <span class="rounded-sm border border-[#bfe3d4] bg-[#f2fbf7] px-2 py-1 text-[9px] font-medium text-[#177f59]">
            质量 <span data-testid="quality-score">{{ scoreText(data.dataQuality.qualityScorePercent) }}</span>
          </span>
        </div>
        <div class="mt-3 space-y-2.5">
          <div v-for="(channel, index) in data.dataQuality.channels" :key="channel.channel" data-testid="quality-channel">
            <div class="flex items-center justify-between text-[10px]">
              <span class="text-[#4e667b]">{{ channel.channel }}</span>
              <span class="num text-[#738699]">{{ channel.batchCount }} 批 · {{ numberText(channel.recordCount) }} 条</span>
            </div>
            <div class="mt-1 h-1.5 overflow-hidden rounded-full bg-[#eff3f6]">
              <div
                class="quality-bar-fill h-full rounded-full"
                :style="{ width: channelBarWidth(channel.recordCount), backgroundColor: QUALITY_BAR_COLORS[index % QUALITY_BAR_COLORS.length] }"
              ></div>
            </div>
          </div>
        </div>
        <div class="mt-3 rounded-sm border border-[#e5edf4] bg-[#f8fbfd] p-2.5" data-testid="recent-imports">
          <div class="flex items-center justify-between">
            <span class="text-[10px] font-medium text-[#4b657b]">最近导入任务</span>
            <RouterLink class="text-[9px] text-[#236a9b] hover:underline" :to="{ path: '/import' }">查看全部</RouterLink>
          </div>
          <p v-if="data.dataQuality.recentImports.length === 0" class="mt-2 text-[9px] text-[#7c8d9d]" data-testid="recent-imports-empty">
            暂无最近导入任务
          </p>
          <div
            v-for="task in data.dataQuality.recentImports"
            :key="task.id"
            class="mt-2 flex items-center justify-between text-[9px]"
            data-testid="recent-import"
          >
            <span class="truncate pr-2 text-[#7c8d9d]">{{ task.fileName }}</span>
            <em
              class="shrink-0 rounded-sm bg-[#eef4fa] px-1.5 py-0.5 not-italic text-[#316c96]"
              :class="task.status === 'COMPLETED' ? 'bg-[#eaf7f1] text-[#19805c]' : ''"
              data-testid="recent-import-status"
            >
              {{ importStatusLabel(task.status) }}
            </em>
          </div>
        </div>
        <a
          class="mt-3 flex h-8 w-full items-center justify-center gap-1.5 rounded border border-[#d2e0eb] bg-white text-[10px] font-medium text-[#2f6083] hover:bg-[#f7fafc]"
          :class="qualityDownloading ? 'pointer-events-none opacity-70' : ''"
          data-testid="quality-download"
          href="#"
          :aria-disabled="qualityDownloading"
          @click.prevent="onDownloadQualityReport"
        >
          <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-document-text-linear" /></svg>
          {{ qualityDownloading ? '正在下载…' : '下载数据质量报告' }}
        </a>
        <p v-if="qualityDownloadError" class="mt-1.5 text-[9px] text-[#a8382f]" data-testid="quality-download-error">
          {{ qualityDownloadError }}
        </p>
      </article>
    </template>
  </section>
</template>
