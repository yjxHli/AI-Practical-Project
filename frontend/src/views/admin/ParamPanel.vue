<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { fetchParams, submitParamUpdate, type ParamVO } from '../../api/params'
import { usePermission } from '../../composables/usePermission'
import { ApiError } from '../../types/api'

/**
 * 参数配置功能区：读取 Nacos 当前值；变更先提交复核单，通过后发布 Nacos 即时生效（不建 sys_param）。
 * Implements: spec.md#REQ-63、REQ-74、AC-75、AC-92；plan.md#3.2 /api/v1/admin/params、#1.4 AD-17。
 */

const { can } = usePermission()
const canConfig = computed(() => can('参数配置'))

const params = ref<ParamVO[]>([])
const drafts = ref<Record<string, string>>({})
const message = ref('')

onMounted(() => {
  if (canConfig.value) {
    void loadParams()
  }
})

async function loadParams(): Promise<void> {
  try {
    params.value = await fetchParams()
    drafts.value = Object.fromEntries(params.value.map((param) => [param.key, param.value]))
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function submit(param: ParamVO): Promise<void> {
  const value = (drafts.value[param.key] ?? '').trim()
  if (!value) {
    message.value = '参数值不能为空'
    return
  }
  try {
    const submitted = await submitParamUpdate(param.key, { value })
    message.value = `已提交复核，复核单编号 ${submitted.approvalId}（通过后生效）`
  } catch (error) {
    message.value = toMessage(error)
  }
}

function toMessage(error: unknown): string {
  return error instanceof ApiError ? error.message : '操作失败，请稍后重试'
}
</script>

<template>
  <section v-if="canConfig" class="param-panel" data-testid="params-panel">
    <header class="panel-header">
      <h3>参数配置</h3>
      <span class="hint">变更需提交复核，复核通过后经 Nacos 发布并即时生效</span>
    </header>

    <p v-if="message" class="panel-message" data-testid="params-message">{{ message }}</p>

    <table v-if="params.length" class="param-table">
      <thead>
        <tr>
          <th>参数键</th>
          <th>说明</th>
          <th>当前值</th>
          <th>新值</th>
          <th>操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="param in params" :key="param.key" :data-testid="`param-row-${param.key}`">
          <td class="param-key">{{ param.key }}</td>
          <td>{{ param.description }}</td>
          <td>{{ param.value }}</td>
          <td>
            <input
              v-model="drafts[param.key]"
              :data-testid="`param-input-${param.key}`"
              :aria-label="`${param.description}新值`"
            />
          </td>
          <td>
            <button
              type="button"
              :data-testid="`param-submit-${param.key}`"
              @click="submit(param)"
            >
              提交复核
            </button>
          </td>
        </tr>
      </tbody>
    </table>
    <p v-else class="empty-state">暂无可配置参数</p>
  </section>
</template>

<style scoped>
.param-panel {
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

.param-table {
  width: 100%;
  margin-top: 12px;
  border-collapse: collapse;
  font-size: 14px;
}

.param-table th,
.param-table td {
  padding: 8px;
  border-bottom: 1px solid #e5e7eb;
  text-align: left;
}

.param-key {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 13px;
}

.panel-message {
  color: #b45309;
}

.empty-state {
  color: #6b7280;
  font-size: 14px;
}
</style>
