<script setup lang="ts">
import { computed } from 'vue'
import type { AiCollabCard } from '../../api/dashboard'

/**
 * 看板 AI 协同岗位结构：环形图展示内部细分占比，并标注总占比与同比 PP。
 * 视觉对齐 prototype.html「AI 协同岗位结构」卡；总占比不可计算时不绘制扇区。
 * Implements: spec.md#REQ-30、AC-72；plan.md#3.1 看板模块。
 */

const props = defineProps<{
  data?: AiCollabCard | null
  loading?: boolean
  empty?: boolean
}>()

const COLORS = ['#1e6c9f', '#45a294', '#b58438']

function percentText(value: number | null | undefined): string {
  return value === null || value === undefined ? '无法计算' : `${value.toFixed(1)}%`
}

/** 环形图中心数值：原型中百分号以更小字号紧随数值。 */
function ratioValue(value: number | null | undefined): string {
  return value === null || value === undefined ? '无法计算' : value.toFixed(1)
}

function ppText(change: AiCollabCard['yoyPp'] | undefined): string {
  if (!change || !change.computable || change.pp === null || change.pp === undefined) {
    return '无法计算'
  }
  return `${change.pp > 0 ? '+' : ''}${change.pp.toFixed(1)} 个百分点`
}

const totalRatio = computed(() => props.data?.totalRatioPercent ?? null)

/** 内部细分结构：子类占 AI 协同岗位总量的比例；总量不可用时不绘制扇区。 */
const segments = computed(() => {
  const data = props.data
  const total = totalRatio.value
  if (!data || total === null || total <= 0) {
    return []
  }
  let offset = 0
  return data.subtypes.map((subtype, index) => {
    const share = subtype.ratioPercent === null
      ? 0
      : Math.max(0, Math.min(100, (subtype.ratioPercent / total) * 100))
    const segment = {
      label: subtype.label,
      share,
      offset,
      color: COLORS[index % COLORS.length]
    }
    offset += share
    return segment
  })
})
</script>

<template>
  <section
    class="rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)]"
    data-testid="ai-collab-structure"
  >
    <p v-if="loading" class="py-6 text-center text-[12px] text-[#7b8b9c]" data-testid="ai-collab-loading">加载中…</p>
    <p v-else-if="empty || !data" class="py-6 text-center text-[12px] text-[#7b8b9c]" data-testid="ai-collab-empty">暂无数据</p>
    <template v-else>
      <div class="flex items-center gap-2.5">
        <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
        <div>
          <h3 class="text-[13px] font-semibold text-[#17344f]">AI 协同岗位结构</h3>
          <p class="mt-0.5 text-[10px] text-[#8b9aa9]">占全部软件岗位比例</p>
        </div>
      </div>

      <div class="mt-3 grid place-items-center">
        <div class="relative h-[132px] w-[132px]">
          <svg viewBox="0 0 140 140" class="h-full w-full -rotate-90" role="img" aria-label="AI 协同岗位结构">
            <circle cx="70" cy="70" r="52" fill="none" stroke="#edf2f6" stroke-width="13" />
            <circle
              v-for="segment in segments"
              :key="segment.label"
              data-testid="ai-collab-segment"
              cx="70"
              cy="70"
              r="52"
              fill="none"
              :stroke="segment.color"
              stroke-width="13"
              pathLength="100"
              :stroke-dasharray="`${segment.share} ${100 - segment.share}`"
              :stroke-dashoffset="-segment.offset"
            />
          </svg>
          <div class="absolute inset-0 grid place-items-center text-center">
            <div>
              <div class="num text-[24px] font-semibold leading-none text-[#173650]">
                <span data-testid="ai-collab-structure-total">{{ ratioValue(totalRatio) }}<span
                  v-if="totalRatio !== null"
                  class="text-[11px] font-normal"
                >%</span></span>
              </div>
              <div class="mt-1 text-[9px] text-[#8192a2]">AI 协同岗位</div>
            </div>
          </div>
        </div>
      </div>

      <div class="mt-2 space-y-2 text-[10px]">
        <div
          v-for="(subtype, index) in data.subtypes"
          :key="subtype.aiCollabType"
          class="flex items-center justify-between"
        >
          <span class="flex items-center gap-1.5 text-[#5e7285]">
            <span class="h-1.5 w-1.5 rounded-sm" :style="{ background: COLORS[index % COLORS.length] }"></span>
            {{ subtype.label }}
          </span>
          <span class="num font-medium text-[#314f67]" data-testid="ai-collab-subtype-ratio">
            {{ percentText(subtype.ratioPercent) }}
          </span>
        </div>
        <div class="flex items-center justify-between border-t border-[#edf2f6] pt-2" data-testid="ai-collab-structure-yoy">
          <span class="text-[#7c8c9c]">同比提升</span>
          <span class="num font-semibold text-[#167f5d]">{{ ppText(data.yoyPp) }}</span>
        </div>
      </div>
    </template>
  </section>
</template>
