<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  correctTagMapping,
  fetchSkillTags,
  fetchTagVersions,
  fetchUnmappedTags,
  type SkillTagVO,
  type TagVersionVO,
  type UnmappedTagVO
} from '../../api/skillTags'
import { useAuthStore } from '../../stores/auth'
import { ROLES, usePermission } from '../../composables/usePermission'
import { ApiError } from '../../types/api'

/**
 * 系统管理页-标签映射校正功能区：未映射标签显式列表、选择标准标签校正（结果为准）、校正记录展示。
 * 原始/抽取标签原文保留在 job_tag，校正只改映射（INV-03）。
 * Implements: spec.md#REQ-08、AC-10、INV-03；plan.md#3.1 /admin、#3.2 /api/v1/skill-tags/unmapped、/mappings/correct。
 */

const { can } = usePermission()
const auth = useAuthStore()
const canTag = computed(
  () => can('标签维护') || auth.user?.role === ROLES.SYS_ADMIN
)

const unmappedTags = ref<UnmappedTagVO[]>([])
const standardTags = ref<SkillTagVO[]>([])
const selections = reactive<Record<number, string>>({})
const correctionRecords = ref<TagVersionVO[]>([])
const message = ref('')

/** 默认仅展示最新 3 条，其余通过“查看全部”弹窗分页校正（用户 2026-12-04 裁决）。 */
const PREVIEW_SIZE = 3
const PAGE_SIZE = 8
const showAll = ref(false)
const page = ref(1)
const previewTags = computed(() => unmappedTags.value.slice(0, PREVIEW_SIZE))
const allPages = computed(() => Math.max(1, Math.ceil(unmappedTags.value.length / PAGE_SIZE)))
const pagedTags = computed(() =>
  unmappedTags.value.slice((page.value - 1) * PAGE_SIZE, page.value * PAGE_SIZE)
)

function openAll(): void {
  page.value = 1
  showAll.value = true
}

function changePage(delta: number): void {
  const next = page.value + delta
  if (next >= 1 && next <= allPages.value) {
    page.value = next
  }
}

onMounted(() => {
  if (canTag.value) {
    void loadUnmapped()
    void loadStandardTags()
  }
})

async function loadUnmapped(): Promise<void> {
  try {
    unmappedTags.value = await fetchUnmappedTags()
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function loadStandardTags(): Promise<void> {
  try {
    const page = await fetchSkillTags({ page: 1, pageSize: 100, status: 'ACTIVE' })
    standardTags.value = page.records
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function correct(tag: UnmappedTagVO): Promise<void> {
  const selected = selections[tag.jobTagId]
  if (!selected) {
    message.value = '请选择标准标签后再校正'
    return
  }
  const standardTagId = Number(selected)
  try {
    await correctTagMapping({ tagId: tag.jobTagId, standardTagId })
    message.value = '校正结果已生效，校正记录已保留'
    await loadUnmapped()
    page.value = Math.min(page.value, allPages.value)
    correctionRecords.value = await fetchTagVersions(standardTagId)
  } catch (error) {
    message.value = toMessage(error)
  }
}

function toMessage(error: unknown): string {
  return error instanceof ApiError ? error.message : '操作失败，请稍后重试'
}
</script>

<template>
  <section v-if="canTag" class="overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)]" data-testid="mapping-panel">
    <div class="border-b border-[#edf2f7] px-4 py-3">
      <div class="flex items-start justify-between gap-2">
        <div class="flex items-center gap-2">
          <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
          <h3 class="text-[13px] font-semibold text-[#17344f]">课程标签映射</h3>
        </div>
        <button
          class="shrink-0 text-[9px] text-[#236a9b] hover:underline"
          type="button"
          data-testid="mapping-view-all"
          @click="openAll"
        >
          查看全部{{ unmappedTags.length > PREVIEW_SIZE ? `（${unmappedTags.length}）` : '' }}
        </button>
      </div>
      <p class="mt-1 text-[10px] text-[#8b9aa9]">默认展示最新 3 条未映射标签；AI 自动映射失败时保留人工兜底（INV-03）</p>
    </div>

    <p
      v-if="message"
      class="mx-4 mt-2 rounded-sm border border-[#f0ddb8] bg-[#fffaf3] px-3 py-2 text-[9px] text-[#96661e]"
      data-testid="mapping-message"
    >
      {{ message }}
    </p>

    <div class="mt-1 divide-y divide-[#edf2f6]">
      <div
        v-for="tag in previewTags"
        :key="tag.jobTagId"
        class="px-4 py-2.5"
        :data-testid="`mapping-row-${tag.jobTagId}`"
      >
        <div class="flex items-start justify-between gap-2">
          <div class="min-w-0">
            <div class="truncate font-medium text-[#2b475d]">{{ tag.tagName }}</div>
            <div class="mt-0.5 text-[8px] text-[#94a2af]">
              #{{ tag.jobTagId }} · 岗位 {{ tag.jobId }} · {{ tag.tagType }} · {{ tag.tagSource }}
            </div>
          </div>
          <span class="shrink-0 rounded-sm border border-[#f0ddb8] bg-[#fff9ed] px-1.5 py-0.5 text-[8px] text-[#96661e]">
            {{ tag.mapStatus === 'UNMAPPED' ? '未映射' : tag.mapStatus }}
          </span>
        </div>
        <div class="mt-1.5 flex items-center gap-2">
          <select
            v-model="selections[tag.jobTagId]"
            class="h-7 min-w-0 flex-1 rounded border border-[#d7e2ec] bg-white px-1.5 text-[9px] text-[#344d62] outline-none"
            :data-testid="`mapping-select-${tag.jobTagId}`"
            :aria-label="`为${tag.tagName}选择标准标签`"
          >
            <option value="">请选择标准标签</option>
            <option v-for="standard in standardTags" :key="standard.id" :value="String(standard.id)">
              {{ standard.tagName }}（{{ standard.tagCode }}）
            </option>
          </select>
          <button class="shrink-0 text-[8.5px] text-[#236a9b] hover:underline" type="button" :data-testid="`mapping-correct-${tag.jobTagId}`" @click="correct(tag)">
            校正
          </button>
        </div>
      </div>
      <p v-if="unmappedTags.length === 0" class="px-4 py-4 text-center text-[9px] text-[#93a1af]">暂无未映射标签</p>
      <p v-else-if="unmappedTags.length > PREVIEW_SIZE" class="px-4 py-2 text-center text-[8.5px] text-[#93a1af]">
        仅展示最新 3 条，其余 {{ unmappedTags.length - PREVIEW_SIZE }} 条请点击右上角“查看全部”
      </p>
    </div>

    <section v-if="correctionRecords.length" class="border-t border-[#edf2f7] px-4 py-3">
      <h4 class="text-[10px] font-semibold text-[#3b566b]">校正记录</h4>
      <ul class="mt-2 divide-y divide-[#edf2f6]">
        <li v-for="record in correctionRecords" :key="record.id" class="py-1.5 text-[9px] text-[#637b8e]" :data-testid="`mapping-record-${record.id}`">
          {{ record.changeType }} · 操作人 {{ record.operator }} · {{ record.createdAt }}
        </li>
      </ul>
    </section>

    <div class="border-t border-[#edf2f7] px-4 py-2 text-[8.5px] text-[#93a1af]">
      校正只改映射关系，原始/抽取标签原文保留
    </div>

    <div
      v-if="showAll"
      class="fixed inset-0 z-50 flex items-center justify-center bg-[#0b2238]/40 p-6"
      role="dialog"
      aria-modal="true"
      aria-label="全部未映射标签"
      data-testid="mapping-modal"
    >
      <div class="flex max-h-[80vh] w-full max-w-[720px] flex-col overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">全部未映射标签（{{ unmappedTags.length }}）</h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">每条可单独选择标准标签校正；校正只改映射关系，原文保留</p>
          </div>
          <button class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]" type="button" aria-label="关闭" @click="showAll = false">
            <svg class="ic text-[18px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>

        <div class="min-h-0 flex-1 overflow-y-auto">
          <div v-for="tag in pagedTags" :key="`all-${tag.jobTagId}`" class="border-b border-[#edf2f6] px-5 py-3" :data-testid="`mapping-all-row-${tag.jobTagId}`">
            <div class="flex items-start justify-between gap-2">
              <div class="min-w-0">
                <div class="truncate text-[10px] font-medium text-[#2b475d]">{{ tag.tagName }}</div>
                <div class="mt-0.5 text-[8px] text-[#94a2af]">#{{ tag.jobTagId }} · 岗位 {{ tag.jobId }} · {{ tag.tagType }} · {{ tag.tagSource }}</div>
              </div>
              <span class="shrink-0 rounded-sm border border-[#f0ddb8] bg-[#fff9ed] px-1.5 py-0.5 text-[8px] text-[#96661e]">
                {{ tag.mapStatus === 'UNMAPPED' ? '未映射' : tag.mapStatus }}
              </span>
            </div>
            <div class="mt-1.5 flex items-center gap-2">
              <select
                v-model="selections[tag.jobTagId]"
                class="h-7 min-w-0 flex-1 rounded border border-[#d7e2ec] bg-white px-1.5 text-[9px] text-[#344d62] outline-none"
                :data-testid="`mapping-all-select-${tag.jobTagId}`"
                :aria-label="`为${tag.tagName}选择标准标签`"
              >
                <option value="">请选择标准标签</option>
                <option v-for="standard in standardTags" :key="standard.id" :value="String(standard.id)">
                  {{ standard.tagName }}（{{ standard.tagCode }}）
                </option>
              </select>
              <button class="shrink-0 text-[8.5px] text-[#236a9b] hover:underline" type="button" :data-testid="`mapping-all-correct-${tag.jobTagId}`" @click="correct(tag)">
                校正
              </button>
            </div>
          </div>
          <p v-if="unmappedTags.length === 0" class="px-5 py-8 text-center text-[10px] text-[#93a1af]">暂无未映射标签</p>
        </div>

        <div class="flex items-center justify-between border-t border-[#edf2f7] px-5 py-2.5 text-[8.5px] text-[#93a1af]">
          <span>共 {{ unmappedTags.length }} 条 · 每页 {{ PAGE_SIZE }} 条</span>
          <span class="flex items-center gap-2">
            <button class="rounded border border-[#d6e2ec] bg-white px-2 py-1 text-[8.5px] text-[#315c7f] hover:bg-[#f7fafc] disabled:opacity-50" type="button" data-testid="mapping-prev" :disabled="page <= 1" @click="changePage(-1)">上一页</button>
            <span class="num" data-testid="mapping-page-info">{{ page }} / {{ allPages }}</span>
            <button class="rounded border border-[#d6e2ec] bg-white px-2 py-1 text-[8.5px] text-[#315c7f] hover:bg-[#f7fafc] disabled:opacity-50" type="button" data-testid="mapping-next" :disabled="page >= allPages" @click="changePage(1)">下一页</button>
          </span>
        </div>
      </div>
    </div>
  </section>
</template>
