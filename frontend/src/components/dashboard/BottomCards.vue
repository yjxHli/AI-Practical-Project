<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import type { BottomCardsData, ChangeRate, DashboardFilter, RegionCity } from '../../api/dashboard'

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
}>()

function rateText(rate: ChangeRate | null | undefined): string {
  if (!rate || !rate.computable || rate.percent === null || rate.percent === undefined) {
    return '无法计算'
  }
  return `${rate.percent.toFixed(1)}%`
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

const skillItems = computed(() => (props.data?.skillRanking.items ?? []).slice(0, 5))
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
          <div v-for="item in skillItems" :key="item.tagId" data-testid="skill-ranking-item">
            <div class="flex items-center justify-between gap-2">
              <span class="truncate text-[11px] text-[#354f67]">
                <span class="num mr-1.5 text-[9px] text-[#9aa7b4]">{{ String(item.rank).padStart(2, '0') }}</span>
                {{ item.tagName }}
              </span>
              <span
                class="num shrink-0 text-[10px] font-medium"
                :class="(item.growthRatePercent ?? 0) >= 0 ? 'text-[#16825b]' : 'text-[#a65a37]'"
                data-testid="skill-ranking-growth"
              >
                {{ growthText(item.growthRatePercent) }}
              </span>
              <span
                v-if="item.isNew"
                class="num shrink-0 rounded-sm bg-[#fff5e8] px-1 text-[9px] font-medium text-[#ad6713]"
                data-testid="skill-ranking-new"
              >
                新晋
              </span>
            </div>
            <div class="mt-1.5 flex items-center gap-2">
              <div class="h-1.5 flex-1 overflow-hidden rounded-full bg-[#edf2f6]">
                <div
                  class="h-full rounded-full bg-[#175f97]"
                  :style="{ width: `${Math.max(item.heatScore, 2)}%` }"
                ></div>
              </div>
              <span class="num w-8 text-right text-[10px] font-semibold text-[#244864]">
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
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]">重点城市 · 有效职位数</p>
            </div>
          </div>
          <span class="rounded-sm border border-[#dbe7f2] bg-[#f8fbfe] px-2 py-1 text-[9px] text-[#5f7b92]">单位：个</span>
        </div>
        <div class="mt-4 space-y-3">
          <div
            v-for="(city, index) in data.regionComparison.cities"
            :key="city.city"
            data-testid="region-city"
          >
            <div class="flex items-center justify-between text-[10px]">
              <span class="flex items-center gap-1.5 text-[#3f576d]">
                <span class="num text-[9px] text-[#a0acb8]">{{ String(index + 1).padStart(2, '0') }}</span>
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
                  【本地】
                </span>
              </span>
              <span class="num font-medium text-[#294d6a]" data-testid="region-city-count">{{ city.jobCount }}</span>
            </div>
            <div class="mt-1.5 h-2 overflow-hidden rounded-sm bg-[#eef3f7]">
              <div class="h-full rounded-sm bg-[#2d73a8]" :style="{ width: barWidth(city) }"></div>
            </div>
          </div>
        </div>
        <div class="mt-3 flex items-center justify-between border-t border-[#eef2f6] pt-2.5 text-[9px] text-[#8b99a8]">
          <span data-testid="region-conclusion">{{ ratioText() }} · {{ data.regionComparison.coreCity }} 为需求核心</span>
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
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]">按岗位需求量排序 · 共 {{ data.jobDetails.total }} 个岗位</p>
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
                <th class="px-3 py-2.5 font-medium">核心技能要求</th>
                <th class="px-4 py-2.5 text-right font-medium">操作</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-[#edf2f6] text-[10.5px] text-[#43586c]">
              <tr v-for="job in data.jobDetails.records" :key="job.jobName" class="hover:bg-[#fafcfe]" data-testid="job-detail-row">
                <td class="px-4 py-2.5 font-medium text-[#253f56]" data-testid="job-detail-name">{{ job.jobName }}</td>
                <td class="num px-3 py-2.5 text-right font-semibold text-[#1d3b55]" data-testid="job-detail-count">
                  {{ job.demandCount }}
                </td>
                <td
                  class="num px-3 py-2.5 text-right"
                  :class="job.yoy.computable ? 'text-[#16815b]' : 'text-[#8b99a8]'"
                  data-testid="job-detail-yoy"
                >
                  {{ rateText(job.yoy) }}
                </td>
                <td class="px-3 py-2.5">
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
                <td class="px-4 py-2.5 text-right">
                  <RouterLink
                    class="text-[10px] text-[#236c9e] hover:underline"
                    data-testid="job-detail-enter"
                    :to="analysisLink({ jobName: job.jobName })"
                  >
                    进入岗位分析
                  </RouterLink>
                </td>
              </tr>
            </tbody>
          </table>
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
          <div v-for="channel in data.dataQuality.channels" :key="channel.channel" data-testid="quality-channel">
            <div class="flex items-center justify-between text-[10px]">
              <span class="text-[#4e667b]">{{ channel.channel }}</span>
              <span class="num text-[#738699]">{{ channel.batchCount }} 批 · {{ channel.recordCount }} 条</span>
            </div>
            <div class="mt-1 h-1.5 overflow-hidden rounded-full bg-[#eff3f6]">
              <div class="quality-bar-fill h-full rounded-full bg-[#1e67a3]" :style="{ width: channelBarWidth(channel.recordCount) }"></div>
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
          data-testid="quality-download"
          :href="data.dataQuality.qualityReportDownloadUrl"
        >
          <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-document-text-linear" /></svg>
          下载数据质量报告
        </a>
      </article>
    </template>
  </section>
</template>
