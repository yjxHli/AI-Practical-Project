<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import type { PendingItemVO, SkillTagCommand, SkillTagQuery, SkillTagVO } from '../../api/skillTags'
import { useLabelStore } from '../../stores/label'
import { useAuthStore } from '../../stores/auth'
import { ROLES, usePermission } from '../../composables/usePermission'
import { ApiError } from '../../types/api'

/**
 * 系统管理页-标签体系维护功能区：标签列表（搜索/筛选/统计列）、新增/修改（保存即生效）、
 * 合并（多选→显式指定保留标签→确认）、待处理事项（同义词建议/低热度提醒）、标签体系概览、变更版本记录。
 * Implements: spec.md#REQ-07、AC-08、AC-67；plan.md#3.1 /admin（技能标签体系维护→数据分析员）。
 */

const { can } = usePermission()
const auth = useAuthStore()
const canTag = computed(
  () => can('标签维护') || auth.user?.role === ROLES.SYS_ADMIN
)
const store = useLabelStore()

const TAG_TYPES = ['技能', '工具', '工程能力']
const STATUS_OPTIONS = [
  { value: 'ACTIVE', label: '启用' },
  { value: 'INACTIVE', label: '停用' }
]
const BAR_COLORS = ['#1d679d', '#347fab', '#2b8d6e', '#8c7cb3', '#b08a51']

const keyword = ref('')
const category = ref('')
const status = ref('')
const message = ref('')

const formVisible = ref(false)
const editingId = ref<number | null>(null)
const form = reactive<SkillTagCommand>(emptyForm())

const selectedIds = ref<number[]>([])
const keepTagId = ref<number | null>(null)

const versionTagId = ref<number | null>(null)

onMounted(() => {
  if (canTag.value) {
    void store.loadTags()
    void store.loadPending()
    void store.loadOverview()
  }
})

function emptyForm(): SkillTagCommand {
  return { tagCode: '', tagName: '', tagType: '技能', category: '', status: 'ACTIVE' }
}

const selectedTags = computed(() =>
  store.tags.filter((tag) => selectedIds.value.includes(tag.id))
)

const categoryOptions = computed(() => store.overview?.categories.map((item) => item.category) ?? [])
const totalPages = computed(() => Math.max(1, Math.ceil(store.total / store.size)))

async function search(): Promise<void> {
  const query: SkillTagQuery = {}
  if (keyword.value.trim()) {
    query.keyword = keyword.value.trim()
  }
  if (category.value) {
    query.category = category.value
  }
  if (status.value) {
    query.status = status.value
  }
  await store.searchTags(query)
}

async function changePage(target: number): Promise<void> {
  if (target < 1 || target > totalPages.value) {
    return
  }
  await store.goToPage(target)
}

async function resetSearch(): Promise<void> {
  keyword.value = ''
  category.value = ''
  status.value = ''
  await store.searchTags({})
}

function openCreate(): void {
  editingId.value = null
  Object.assign(form, emptyForm())
  formVisible.value = true
  message.value = ''
}

function openEdit(tag: SkillTagVO): void {
  editingId.value = tag.id
  Object.assign(form, {
    tagCode: tag.tagCode,
    tagName: tag.tagName,
    tagType: tag.tagType,
    category: tag.category,
    status: tag.status
  })
  formVisible.value = true
  message.value = ''
}

async function save(): Promise<void> {
  if (!form.tagCode.trim() || !form.tagName.trim()) {
    message.value = '标签编码与名称不能为空'
    return
  }
  if (!form.category.trim()) {
    message.value = '标签分类不能为空'
    return
  }
  try {
    if (editingId.value === null) {
      await store.createTag({ ...form })
      message.value = '已保存，标签即刻生效（无审核流程），可立即用于映射与检索'
    } else {
      await store.updateTag(editingId.value, { ...form })
      message.value = '已保存，标签修改即刻生效'
    }
    formVisible.value = false
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function confirmMerge(): Promise<void> {
  if (selectedIds.value.length < 2) {
    message.value = '请至少选择两个语义相同的标签'
    return
  }
  if (keepTagId.value === null) {
    message.value = '请指定保留标签'
    return
  }
  const mergedTagIds = selectedIds.value.filter((id) => id !== keepTagId.value)
  if (mergedTagIds.length === 0) {
    message.value = '请指定保留标签'
    return
  }
  try {
    const result = await store.merge(keepTagId.value, mergedTagIds)
    message.value = `合并成功：保留标签 ${result.keepTagId}，影响映射 ${result.affectedMappingCount} 条（统计口径已同步更新）`
    selectedIds.value = []
    keepTagId.value = null
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function acceptSuggestion(item: PendingItemVO): Promise<void> {
  if (item.keepTagId === null) {
    message.value = '待处理事项缺少保留标签，无法采纳'
    return
  }
  try {
    const result = await store.acceptPending(item.id, item.keepTagId)
    message.value = `已采纳同义词合并建议，影响映射 ${result.affectedMappingCount} 条`
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function showVersions(tag: SkillTagVO): Promise<void> {
  versionTagId.value = tag.id
  await store.loadVersions(tag.id)
}

function itemTypeText(itemType: string): string {
  if (itemType === 'SYNONYM_MERGE') {
    return '同义词合并建议'
  }
  if (itemType === 'LOW_HEAT_CLEAN') {
    return '低热度清理提醒'
  }
  return itemType
}

function statusText(value: string): string {
  return value === 'ACTIVE' ? '启用' : '停用'
}

function toMessage(error: unknown): string {
  return error instanceof ApiError ? error.message : '操作失败，请稍后重试'
}
</script>

<template>
  <section v-if="canTag" class="space-y-4" data-testid="tag-admin-panel">
    <article class="overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)]">
      <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] px-4 py-3">
        <div>
          <h3 class="text-[13px] font-semibold text-[#17344f]">技能标签列表</h3>
          <p class="mt-0.5 text-[10px] text-[#8b9aa9]">维护标签名称、分类、同义词与关联岗位，保持产业口径一致</p>
        </div>
        <div class="flex items-center gap-2">
          <button
            class="h-7 rounded border border-[#d6e2ec] px-2.5 text-[9px] text-[#315c7f] hover:bg-[#f7fafc] disabled:cursor-not-allowed disabled:opacity-50"
            type="button"
            disabled
            title="本期未开放"
          >
            导出
          </button>
          <button
            class="flex h-7 items-center gap-1 rounded bg-[#eef6fc] px-2.5 text-[9px] text-[#22638e] hover:bg-[#e2f0fa]"
            type="button"
            data-testid="tag-create"
            @click="openCreate"
          >
            <svg class="ic text-[12px]" aria-hidden="true"><use href="#i-add-circle-linear" /></svg>
            新增标签
          </button>
        </div>
      </div>

      <p
        v-if="message"
        class="mx-4 mt-2 rounded-sm border border-[#f0ddb8] bg-[#fffaf3] px-3 py-2 text-[9px] text-[#96661e]"
        data-testid="tag-message"
      >
        {{ message }}
      </p>

      <div class="flex flex-wrap items-center gap-2 border-b border-[#edf2f7] bg-[#fbfcfd] px-4 py-2">
        <div class="flex h-7 min-w-[170px] items-center gap-1.5 rounded border border-[#d8e3ed] bg-white px-2">
          <svg class="ic text-[13px] text-[#8999a8]" aria-hidden="true"><use href="#i-magnifer-linear" /></svg>
          <input
            v-model="keyword"
            class="h-full w-full border-0 bg-transparent p-0 text-[10px] text-[#344d62] outline-none placeholder:text-[#a0acb8]"
            data-testid="tag-search-keyword"
            aria-label="按名称或编码搜索"
            placeholder="搜索标签名称 / 编码"
          />
        </div>
        <select
          v-model="category"
          class="h-7 rounded border border-[#d8e3ed] bg-white px-2 text-[9px] text-[#425c71] outline-none"
          data-testid="tag-filter-category"
          aria-label="按分类筛选"
        >
          <option value="">全部分类</option>
          <option v-for="item in categoryOptions" :key="item" :value="item">{{ item }}</option>
        </select>
        <select
          v-model="status"
          class="h-7 rounded border border-[#d8e3ed] bg-white px-2 text-[9px] text-[#425c71] outline-none"
          data-testid="tag-filter-status"
          aria-label="按状态筛选"
        >
          <option value="">全部状态</option>
          <option v-for="option in STATUS_OPTIONS" :key="option.value" :value="option.value">{{ option.label }}</option>
        </select>
        <button class="h-7 rounded bg-[#0f5b96] px-3 text-[9px] font-medium text-white hover:bg-[#0b4a7a]" type="button" data-testid="tag-search" @click="search">
          搜索
        </button>
        <button class="h-7 rounded border border-[#d3dfe9] bg-white px-3 text-[9px] text-[#5e7284] hover:bg-[#f7fafc]" type="button" data-testid="tag-search-reset" @click="resetSearch">
          重置
        </button>
        <span class="ml-auto text-[8px] text-[#98a5b1]" data-testid="tag-total">共 {{ store.total }} 项</span>
      </div>

      <div class="overflow-x-auto">
        <table class="w-full min-w-[760px] border-collapse text-left">
          <thead class="bg-[#f7f9fb] text-[9px] text-[#718396]">
            <tr>
              <th class="w-8 px-2 py-2.5 font-medium">选择</th>
              <th class="px-3 py-2.5 font-medium">标签编码</th>
              <th class="px-3 py-2.5 font-medium">技能标签</th>
              <th class="px-3 py-2.5 font-medium">分类</th>
              <th class="px-3 py-2.5 text-right font-medium">关联岗位</th>
              <th class="px-3 py-2.5 text-right font-medium">热度指数</th>
              <th class="px-3 py-2.5 text-right font-medium">同比</th>
              <th class="px-3 py-2.5 font-medium">状态</th>
              <th class="px-3 py-2.5 text-right font-medium">操作</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-[#edf2f6] text-[9.5px] text-[#455b6f]">
            <tr v-for="tag in store.tags" :key="tag.id" class="hover:bg-[#fafcfe]" :data-testid="`tag-row-${tag.id}`">
              <td class="px-2 py-2.5">
                <input
                  v-model="selectedIds"
                  type="checkbox"
                  :value="tag.id"
                  :data-testid="`tag-select-${tag.id}`"
                  :aria-label="`选择${tag.tagName}`"
                />
              </td>
              <td class="px-3 py-2.5">
                <span class="rounded-sm bg-[#f1f5f8] px-1.5 py-0.5 font-mono text-[8px] text-[#4e6a80]">{{ tag.tagCode }}</span>
              </td>
              <td class="px-3 py-2.5">
                <div class="font-medium text-[#2b475d]">{{ tag.tagName }}</div>
                <div class="text-[8px] text-[#94a2af]">{{ tag.tagType }}</div>
              </td>
              <td class="px-3 py-2.5">
                <span class="rounded-sm bg-[#eef5fb] px-1.5 py-0.5 text-[8px] text-[#34668a]">{{ tag.category }}</span>
              </td>
              <td class="num px-3 py-2.5 text-right">{{ tag.relatedJobCount }}</td>
              <td class="num px-3 py-2.5 text-right font-semibold">{{ tag.heatIndex }}</td>
              <td
                class="num px-3 py-2.5 text-right"
                :class="tag.yoy === null ? 'text-[#94a2af]' : tag.yoy >= 0 ? 'text-[#16815b]' : 'text-[#a5623d]'"
              >
                {{ tag.yoy === null ? '无法计算' : `${tag.yoy > 0 ? '+' : ''}${tag.yoy}%` }}
              </td>
              <td class="px-3 py-2.5">
                <span
                  class="rounded-sm border px-1.5 py-0.5 text-[8px]"
                  :class="tag.status === 'ACTIVE'
                    ? 'border-[#cfe3d9] bg-[#f2fbf7] text-[#177f59]'
                    : 'border-[#dae2ea] bg-[#f5f7f9] text-[#748696]'"
                >
                  {{ statusText(tag.status) }}
                </span>
              </td>
              <td class="px-3 py-2.5">
                <div class="flex flex-wrap items-center justify-end gap-1.5">
                  <button class="text-[8.5px] text-[#236a9b] hover:underline" type="button" :data-testid="`tag-edit-${tag.id}`" @click="openEdit(tag)">
                    编辑
                  </button>
                  <button class="text-[8.5px] text-[#236a9b] hover:underline" type="button" :data-testid="`tag-versions-${tag.id}`" @click="showVersions(tag)">
                    版本
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
        <p v-if="store.tags.length === 0" class="px-4 py-4 text-center text-[9px] text-[#93a1af]">暂无标签</p>
      </div>

      <div class="flex items-center justify-between border-t border-[#edf2f7] px-4 py-2 text-[8.5px] text-[#93a1af]">
        <span>标签变更需记录版本 · 共 {{ store.total }} 项</span>
        <div class="flex items-center gap-2" data-testid="tag-pager">
          <button
            class="h-6 rounded border border-[#d6e2ec] bg-white px-2 text-[8.5px] text-[#315c7f] hover:bg-[#f7fafc] disabled:cursor-not-allowed disabled:opacity-40"
            type="button"
            :disabled="store.page <= 1"
            data-testid="tag-prev-page"
            @click="changePage(store.page - 1)"
          >
            上一页
          </button>
          <span>第 {{ store.page }} / {{ totalPages }} 页</span>
          <button
            class="h-6 rounded border border-[#d6e2ec] bg-white px-2 text-[8.5px] text-[#315c7f] hover:bg-[#f7fafc] disabled:cursor-not-allowed disabled:opacity-40"
            type="button"
            :disabled="store.page >= totalPages"
            data-testid="tag-next-page"
            @click="changePage(store.page + 1)"
          >
            下一页
          </button>
        </div>
      </div>

      <section class="flex flex-wrap items-center gap-2 border-t border-[#edf2f7] bg-[#fbfcfd] px-4 py-2.5">
        <span class="text-[9px] text-[#5f7386]">已选 {{ selectedIds.length }} 个标签</span>
        <select
          v-model="keepTagId"
          class="h-7 rounded border border-[#d7e2ec] bg-white px-1.5 text-[9px] text-[#344d62] outline-none"
          data-testid="tag-merge-keep"
          aria-label="指定保留标签"
        >
          <option :value="null">请选择保留标签</option>
          <option v-for="tag in selectedTags" :key="tag.id" :value="tag.id">{{ tag.tagName }}</option>
        </select>
        <button class="h-7 rounded bg-[#0f5b96] px-3 text-[9px] font-medium text-white hover:bg-[#0b4a7a]" type="button" data-testid="tag-merge-confirm" @click="confirmMerge">
          确认合并
        </button>
        <span class="text-[8px] text-[#93a1af]">合并后源标签停用，关联岗位数累加至保留标签</span>
      </section>

      <section v-if="versionTagId !== null && store.versions.length" class="border-t border-[#edf2f7] px-4 py-3">
        <h4 class="text-[10px] font-semibold text-[#3b566b]">变更版本记录</h4>
        <ul class="mt-2 divide-y divide-[#edf2f6]">
          <li v-for="version in store.versions" :key="version.id" class="py-1.5 text-[9px] text-[#637b8e]" :data-testid="`tag-version-${version.id}`">
            {{ version.changeType }} · 操作人 {{ version.operator }} · {{ version.createdAt }}
          </li>
        </ul>
      </section>
    </article>

    <article v-if="store.overview" class="rounded-md border border-[#dbe5ef] bg-white p-4" data-testid="tag-overview">
      <div class="flex items-center justify-between">
        <div class="flex items-center gap-2">
          <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
          <h3 class="text-[13px] font-semibold text-[#17344f]">标签体系概览</h3>
        </div>
        <span class="text-[8px] text-[#8b9aa9]">{{ store.overview.totalTags }} 项</span>
      </div>
      <div class="mt-3 space-y-2.5">
        <div v-for="(item, index) in store.overview.categories" :key="item.category">
          <div class="flex items-center justify-between text-[9px]">
            <span class="text-[#506a7e]">{{ item.category }}</span>
            <span class="num text-[#637f93]">{{ item.tagCount }} 项 · {{ item.ratio }}%</span>
          </div>
          <div class="mt-1 h-1.5 overflow-hidden rounded-full bg-[#edf2f6]">
            <div
              class="h-full rounded-full"
              :style="{ width: `${Math.min(100, item.ratio)}%`, backgroundColor: BAR_COLORS[index % BAR_COLORS.length] }"
            ></div>
          </div>
        </div>
      </div>
    </article>

    <article class="rounded-md border border-[#dbe5ef] bg-white p-4">
      <div class="flex items-center gap-2">
        <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
        <h3 class="text-[13px] font-semibold text-[#17344f]">待处理事项</h3>
      </div>
      <div class="mt-2 divide-y divide-[#edf2f6]">
        <div
          v-for="item in store.pendingItems"
          :key="item.id"
          class="flex items-start justify-between gap-2 py-2"
          :data-testid="`tag-pending-${item.id}`"
        >
          <div>
            <div class="text-[9.5px] font-medium text-[#3b566b]">{{ itemTypeText(item.itemType) }}</div>
            <div class="mt-0.5 text-[8px] text-[#93a1ae]">
              <template v-if="item.itemType === 'SYNONYM_MERGE'">
                建议保留「{{ item.keepTagName ?? item.keepTagId }}」，合并
                {{ (item.mergedTagNames ?? item.mergedTagIds ?? []).join('、') }}
              </template>
              <template v-else>
                连续 3 季度低热度，建议清理：
                {{ (item.lowHeatTagNames ?? item.lowHeatTagIds ?? []).join('、') }}
              </template>
            </div>
          </div>
          <button
            v-if="item.itemType === 'SYNONYM_MERGE'"
            class="shrink-0 text-[8.5px] text-[#236a9b] hover:underline"
            type="button"
            :data-testid="`tag-pending-accept-${item.id}`"
            @click="acceptSuggestion(item)"
          >
            采纳
          </button>
        </div>
      </div>
      <p v-if="!store.pendingItems.length" class="mt-2 text-[9px] text-[#93a1af]">暂无待处理事项</p>
    </article>

    <div v-if="formVisible" class="fixed inset-0 z-50 flex items-center justify-center bg-[#0b2238]/40 p-6">
      <div class="w-full max-w-[480px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">{{ editingId === null ? '新增技能标签' : '编辑技能标签' }}</h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">保存即生效，变更将同步影响岗位匹配与技能热度</p>
          </div>
          <button class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]" type="button" aria-label="关闭" @click="formVisible = false">
            <svg class="ic text-[19px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <form class="p-5" @submit.prevent="save">
          <div class="grid grid-cols-2 gap-3">
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">标签编码</span>
              <input v-model="form.tagCode" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="tag-form-code" aria-label="标签编码" placeholder="如 SK-LLM-001" />
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">标签名称</span>
              <input v-model="form.tagName" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="tag-form-name" aria-label="标签名称" placeholder="如 大模型应用开发" />
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">标签类型</span>
              <select v-model="form.tagType" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="tag-form-type" aria-label="标签类型">
                <option v-for="type in TAG_TYPES" :key="type" :value="type">{{ type }}</option>
              </select>
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">标签分类</span>
              <input v-model="form.category" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="tag-form-category" aria-label="标签分类" placeholder="如 AI 工程" />
            </label>
            <label class="col-span-2 block">
              <span class="text-[10px] font-medium text-[#536b7e]">标签状态</span>
              <select v-model="form.status" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="tag-form-status" aria-label="标签状态">
                <option v-for="option in STATUS_OPTIONS" :key="option.value" :value="option.value">{{ option.label }}</option>
              </select>
            </label>
          </div>
          <div class="mt-4 flex justify-end gap-2">
            <button class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284] hover:bg-[#f7fafc]" type="button" @click="formVisible = false">
              取消
            </button>
            <button class="h-8 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a]" type="button" data-testid="tag-save" @click="save">
              保存
            </button>
          </div>
        </form>
      </div>
    </div>
  </section>
</template>
