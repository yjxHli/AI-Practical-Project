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
  <section v-if="canTag" class="mapping-panel" data-testid="mapping-panel">
    <header class="panel-header">
      <h3>标签映射校正</h3>
      <span class="hint">未映射标签显式标记；校正结果为准，原始标签原文保留（INV-03）</span>
    </header>

    <p v-if="message" class="panel-message" data-testid="mapping-message">{{ message }}</p>

    <table v-if="unmappedTags.length" class="mapping-table">
      <thead>
        <tr>
          <th>标签ID</th>
          <th>岗位ID</th>
          <th>标签原文</th>
          <th>类型</th>
          <th>来源</th>
          <th>映射状态</th>
          <th>选择标准标签</th>
          <th>操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="tag in unmappedTags" :key="tag.jobTagId" :data-testid="`mapping-row-${tag.jobTagId}`">
          <td>{{ tag.jobTagId }}</td>
          <td>{{ tag.jobId }}</td>
          <td>{{ tag.tagName }}</td>
          <td>{{ tag.tagType }}</td>
          <td>{{ tag.tagSource }}</td>
          <td>{{ tag.mapStatus === 'UNMAPPED' ? '未映射' : tag.mapStatus }}</td>
          <td>
            <select v-model="selections[tag.jobTagId]" :data-testid="`mapping-select-${tag.jobTagId}`" :aria-label="`为${tag.tagName}选择标准标签`">
              <option value="">请选择标准标签</option>
              <option v-for="standard in standardTags" :key="standard.id" :value="String(standard.id)">
                {{ standard.tagName }}（{{ standard.tagCode }}）
              </option>
            </select>
          </td>
          <td>
            <button type="button" :data-testid="`mapping-correct-${tag.jobTagId}`" @click="correct(tag)">校正</button>
          </td>
        </tr>
      </tbody>
    </table>
    <p v-else class="empty-state">暂无未映射标签</p>

    <section v-if="correctionRecords.length" class="correction-records">
      <h4>校正记录</h4>
      <ul>
        <li v-for="record in correctionRecords" :key="record.id" :data-testid="`mapping-record-${record.id}`">
          {{ record.changeType }} · 操作人 {{ record.operator }} · {{ record.createdAt }}
        </li>
      </ul>
    </section>
  </section>
</template>

<style scoped>
.mapping-panel {
  padding: 0;
  border: none;
}

.panel-header {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.hint {
  color: #6b7280;
  font-size: 12px;
}

.panel-message {
  color: #b45309;
}

.mapping-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}

.mapping-table th,
.mapping-table td {
  padding: 8px;
  border-bottom: 1px solid #e5e7eb;
  text-align: left;
}

.empty-state {
  color: #6b7280;
  font-size: 14px;
}
</style>
