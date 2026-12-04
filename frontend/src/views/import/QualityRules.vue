<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  fetchCleanRules,
  fetchQualityLedger,
  updateCleanRule,
  type CleanRule,
  type QualityLedger
} from '../../api/quality'
import { usePermission } from '../../composables/usePermission'
import { ApiError } from '../../types/api'

/**
 * 清洗规则与质量处理台账功能区：规则启停/参数保存 + 按批次查询台账。
 * Implements: spec.md#REQ-76、AC-94；plan.md#3.2 /api/v1/quality/rules、/api/v1/quality/ledger。
 */

const { can } = usePermission()
const canQuality = computed(() => can('数据质量管理'))

const rules = ref<CleanRule[]>([])
const ledger = ref<QualityLedger[]>([])
const ledgerTotal = ref(0)
const batchId = ref('')
const message = ref('')
const ledgerMessage = ref('')

onMounted(() => {
  if (canQuality.value) {
    void loadRules()
  }
})

async function loadRules(): Promise<void> {
  try {
    rules.value = await fetchCleanRules()
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function saveRule(rule: CleanRule): Promise<void> {
  try {
    const params = rule.params && rule.params.trim().length > 0 ? rule.params : null
    const updated = await updateCleanRule({
      ruleCode: rule.ruleCode,
      enabled: rule.enabled,
      params
    })
    message.value = '规则已保存'
    rule.params = updated.params
    rule.updatedBy = updated.updatedBy
    rule.updatedAt = updated.updatedAt
    await loadRules()
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function queryLedger(): Promise<void> {
  try {
    const page = await fetchQualityLedger(batchId.value, 1, 10)
    ledger.value = page.records
    ledgerTotal.value = page.total
    ledgerMessage.value = ''
  } catch (error) {
    ledgerMessage.value = toMessage(error)
  }
}

function toMessage(error: unknown): string {
  return error instanceof ApiError ? error.message : '操作失败，请稍后重试'
}
</script>

<template>
  <section v-if="canQuality" class="quality-panel" data-testid="quality-panel">
    <header class="panel-header">
      <h3>清洗规则</h3>
    </header>
    <p v-if="message" class="panel-message" data-testid="quality-message">{{ message }}</p>

    <table v-if="rules.length" class="quality-table">
      <thead>
        <tr>
          <th>规则</th>
          <th>启用</th>
          <th>参数（JSON）</th>
          <th>最近变更</th>
          <th>操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="rule in rules" :key="rule.ruleCode" :data-testid="`quality-rule-${rule.ruleCode}`">
          <td>{{ rule.ruleName }}</td>
          <td>
            <input
              v-model="rule.enabled"
              type="checkbox"
              :data-testid="`quality-enabled-${rule.ruleCode}`"
            />
          </td>
          <td>
            <input
              v-model="rule.params"
              :data-testid="`quality-params-${rule.ruleCode}`"
              placeholder="如 {&quot;min&quot;:1,&quot;max&quot;:100}"
            />
          </td>
          <td class="change-trace">
            {{ rule.updatedBy || '未变更' }}
            <span v-if="rule.updatedAt"> · {{ rule.updatedAt }}</span>
          </td>
          <td>
            <button
              type="button"
              :data-testid="`quality-save-${rule.ruleCode}`"
              @click="saveRule(rule)"
            >
              保存
            </button>
          </td>
        </tr>
      </tbody>
    </table>
    <p v-else class="empty-state">暂无清洗规则（需初始化内置规则）</p>

    <section class="ledger">
      <header class="panel-header">
        <h3>质量处理台账</h3>
        <div class="ledger-query">
          <input v-model="batchId" data-testid="ledger-batch-id" placeholder="批次编码（可空=全部）" />
          <button type="button" data-testid="ledger-query" @click="queryLedger">查询</button>
        </div>
      </header>
      <p v-if="ledgerMessage" class="panel-message" data-testid="ledger-message">{{ ledgerMessage }}</p>

      <table v-if="ledger.length" class="quality-table" data-testid="ledger-table">
        <thead>
          <tr>
            <th>批次</th>
            <th>问题类型</th>
            <th>数据量</th>
            <th>处理动作</th>
            <th>规则</th>
            <th>处理人</th>
            <th>处理时间</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in ledger" :key="row.id">
            <td>{{ row.importTaskCode }}</td>
            <td>{{ row.issueType }}</td>
            <td>{{ row.recordCount }}</td>
            <td>{{ row.action }}</td>
            <td>{{ row.ruleCode || '—' }}</td>
            <td>{{ row.handledBy }}</td>
            <td>{{ row.handledAt }}</td>
          </tr>
        </tbody>
      </table>
      <p v-else class="empty-state" data-testid="ledger-empty">暂无台账记录</p>
      <p v-if="ledgerTotal > 0" class="ledger-total">共 {{ ledgerTotal }} 条</p>
    </section>
  </section>
</template>

<style scoped>
.quality-panel {
  margin-top: 24px;
  padding: 16px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.ledger-query {
  display: flex;
  gap: 8px;
}

.quality-table {
  width: 100%;
  margin-top: 12px;
  border-collapse: collapse;
  font-size: 14px;
}

.quality-table th,
.quality-table td {
  padding: 8px;
  border-bottom: 1px solid #e5e7eb;
  text-align: left;
}

.change-trace {
  color: #6b7280;
  font-size: 12px;
}

.panel-message {
  color: #b45309;
}

.empty-state {
  color: #6b7280;
  font-size: 14px;
}

.ledger {
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px dashed #e5e7eb;
}

.ledger-total {
  margin-top: 8px;
  color: #6b7280;
  font-size: 13px;
}
</style>
