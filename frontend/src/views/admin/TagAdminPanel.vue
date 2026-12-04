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
  <section v-if="canTag" class="tag-panel" data-testid="tag-admin-panel">
    <header class="panel-header">
      <div>
        <h3>技能标签列表</h3>
        <span class="hint">维护标准技能热度、关系与标签映射，保持产业口径一致</span>
      </div>
      <div class="panel-actions">
        <button type="button" disabled title="本期未开放">导出标签</button>
        <button type="button" class="primary" data-testid="tag-create" @click="openCreate">新增标签</button>
      </div>
    </header>

    <p v-if="message" class="panel-message" data-testid="tag-message">{{ message }}</p>

    <div class="tag-layout">
      <div class="tag-main">
    <section class="toolbar">
      <input v-model="keyword" data-testid="tag-search-keyword" aria-label="按名称或编码搜索" placeholder="按名称/编码搜索" />
      <select v-model="category" data-testid="tag-filter-category" aria-label="按分类筛选">
        <option value="">全部分类</option>
        <option v-for="item in categoryOptions" :key="item" :value="item">{{ item }}</option>
      </select>
      <select v-model="status" data-testid="tag-filter-status" aria-label="按状态筛选">
        <option value="">全部状态</option>
        <option v-for="option in STATUS_OPTIONS" :key="option.value" :value="option.value">{{ option.label }}</option>
      </select>
      <button type="button" data-testid="tag-search" @click="search">搜索</button>
      <button type="button" data-testid="tag-search-reset" @click="resetSearch">重置</button>
      <span class="toolbar__total" data-testid="tag-total">共 {{ store.total }} 项</span>
    </section>

    <form v-if="formVisible" class="tag-form" @submit.prevent="save">
      <input v-model="form.tagCode" data-testid="tag-form-code" aria-label="标签编码" placeholder="标签编码" />
      <input v-model="form.tagName" data-testid="tag-form-name" aria-label="标签名称" placeholder="标签名称" />
      <select v-model="form.tagType" data-testid="tag-form-type" aria-label="标签类型">
        <option v-for="type in TAG_TYPES" :key="type" :value="type">{{ type }}</option>
      </select>
      <input v-model="form.category" data-testid="tag-form-category" aria-label="标签分类" placeholder="独立分类" />
      <select v-model="form.status" data-testid="tag-form-status" aria-label="标签状态">
        <option v-for="option in STATUS_OPTIONS" :key="option.value" :value="option.value">{{ option.label }}</option>
      </select>
      <button type="button" class="primary" data-testid="tag-save" @click="save">保存</button>
    </form>

    <table v-if="store.tags.length" class="tag-table">
      <thead>
        <tr>
          <th>选择</th>
          <th>标签编码</th>
          <th>名称</th>
          <th>类型</th>
          <th>分类</th>
          <th>关联岗位数</th>
          <th>热度指数</th>
          <th>同比</th>
          <th>状态</th>
          <th>操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="tag in store.tags" :key="tag.id" :data-testid="`tag-row-${tag.id}`">
          <td>
            <input v-model="selectedIds" type="checkbox" :value="tag.id" :data-testid="`tag-select-${tag.id}`" :aria-label="`选择${tag.tagName}`" />
          </td>
          <td>{{ tag.tagCode }}</td>
          <td>{{ tag.tagName }}</td>
          <td>{{ tag.tagType }}</td>
          <td>{{ tag.category }}</td>
          <td>{{ tag.relatedJobCount }}</td>
          <td>{{ tag.heatIndex }}</td>
          <td>{{ tag.yoy === null ? '无法计算' : tag.yoy }}</td>
          <td>{{ statusText(tag.status) }}</td>
          <td class="actions">
            <button type="button" :data-testid="`tag-edit-${tag.id}`" @click="openEdit(tag)">修改</button>
            <button type="button" :data-testid="`tag-versions-${tag.id}`" @click="showVersions(tag)">版本</button>
          </td>
        </tr>
      </tbody>
    </table>
    <p v-else class="empty-state">暂无标签</p>

    <div class="pager" data-testid="tag-pager">
      <button
        type="button"
        :disabled="store.page <= 1"
        data-testid="tag-prev-page"
        @click="changePage(store.page - 1)"
      >
        上一页
      </button>
      <span>第 {{ store.page }} / {{ totalPages }} 页</span>
      <button
        type="button"
        :disabled="store.page >= totalPages"
        data-testid="tag-next-page"
        @click="changePage(store.page + 1)"
      >
        下一页
      </button>
    </div>

    <section class="merge-bar">
      <span>已选 {{ selectedIds.length }} 个标签</span>
      <select v-model="keepTagId" data-testid="tag-merge-keep" aria-label="指定保留标签">
        <option :value="null">请选择保留标签</option>
        <option v-for="tag in selectedTags" :key="tag.id" :value="tag.id">{{ tag.tagName }}</option>
      </select>
      <button type="button" class="primary" data-testid="tag-merge-confirm" @click="confirmMerge">确认合并</button>
    </section>

    <section v-if="versionTagId !== null && store.versions.length" class="versions">
      <h4>变更版本记录</h4>
      <ul>
        <li v-for="version in store.versions" :key="version.id" :data-testid="`tag-version-${version.id}`">
          {{ version.changeType }} · 操作人 {{ version.operator }} · {{ version.createdAt }}
        </li>
      </ul>
    </section>

      </div>

      <aside class="tag-side">
        <section v-if="store.overview" class="overview" data-testid="tag-overview">
          <h4>标签体系概览</h4>
          <p>标签总数：{{ store.overview.totalTags }}</p>
          <ul>
            <li v-for="item in store.overview.categories" :key="item.category">
              <span class="overview__name">{{ item.category }}：{{ item.tagCount }} 项（{{ item.ratio }}%）</span>
              <span class="overview__bar">
                <i :style="{ width: `${Math.min(100, item.ratio)}%` }" />
              </span>
            </li>
          </ul>
        </section>

        <section class="pending">
          <h4>待处理事项</h4>
          <ul>
            <li v-for="item in store.pendingItems" :key="item.id" :data-testid="`tag-pending-${item.id}`">
              <span class="pending-type">{{ itemTypeText(item.itemType) }}</span>
              <span v-if="item.itemType === 'SYNONYM_MERGE'">
                建议保留「{{ item.keepTagName ?? item.keepTagId }}」，合并
                {{ (item.mergedTagNames ?? item.mergedTagIds ?? []).join('、') }}
                <button type="button" :data-testid="`tag-pending-accept-${item.id}`" @click="acceptSuggestion(item)">采纳</button>
              </span>
              <span v-else>
                连续 3 季度低热度，建议清理：
                {{ (item.lowHeatTagNames ?? item.lowHeatTagIds ?? []).join('、') }}
              </span>
            </li>
          </ul>
          <p v-if="!store.pendingItems.length" class="empty-state">暂无待处理事项</p>
        </section>
      </aside>
    </div>
  </section>
</template>

<style scoped>
.tag-panel {
  padding: 0;
  border: none;
}

.panel-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.panel-header h3 {
  margin: 0 0 4px;
  font-size: 15px;
}

.panel-actions {
  display: flex;
  gap: 8px;
}

.tag-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
  gap: 16px;
  align-items: start;
  margin-top: 12px;
}

.tag-main {
  min-width: 0;
}

.tag-side {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.overview,
.pending {
  padding: 12px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.overview h4,
.pending h4 {
  margin: 0 0 8px;
}

.pending ul {
  padding: 0;
  margin: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.pending li {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 8px;
  border: 1px solid #eef0f3;
  border-radius: 6px;
  font-size: 12px;
}

.pending-type {
  font-weight: 600;
  color: #374151;
}

.hint {
  color: #6b7280;
  font-size: 12px;
}

.toolbar,
.merge-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin: 12px 0;
}

.toolbar__total {
  margin-left: auto;
  font-size: 12px;
  color: #6b7280;
}

.pager {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 12px;
  font-size: 12px;
  color: #6b7280;
}

.pager button:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.overview ul {
  padding: 0;
  list-style: none;
}

.overview li {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 8px;
  font-size: 13px;
}

.overview__bar {
  height: 6px;
  overflow: hidden;
  border-radius: 999px;
  background: #edf2f6;
}

.overview__bar i {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: #1d679d;
}

.tag-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}

.tag-table th,
.tag-table td {
  padding: 8px;
  border-bottom: 1px solid #e5e7eb;
  text-align: left;
}

.actions button {
  margin-right: 6px;
}

.tag-form {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 12px 0;
}

.panel-message {
  color: #b45309;
}

.empty-state {
  color: #6b7280;
  font-size: 14px;
}

.primary {
  font-weight: 600;
}

@media (max-width: 1100px) {
  .tag-layout {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
