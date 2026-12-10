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
  <section v-if="canQuality" data-testid="quality-panel">
    <article class="rounded-md border border-[#dbe5ef] bg-white p-4">
      <div class="flex flex-wrap items-center justify-between gap-2">
        <div class="flex items-center gap-2">
          <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
          <h3 class="text-[13px] font-semibold text-[#17344f]">清洗规则</h3>
        </div>
        <span class="text-[9px] text-[#8a99a7]">规则启停与参数调整写入审计日志</span>
      </div>
      <p v-if="message" class="mt-2 rounded-sm border border-[#cfe3d9] bg-[#f2fbf7] px-2.5 py-1.5 text-[9px] text-[#177f59]" data-testid="quality-message">{{ message }}</p>

      <div v-if="rules.length" class="mt-2 divide-y divide-[#edf2f6]">
        <div v-for="rule in rules" :key="rule.ruleCode" class="flex flex-wrap items-center gap-2 py-2.5" :data-testid="`quality-rule-${rule.ruleCode}`">
          <div class="min-w-[140px] flex-1">
            <div class="text-[10px] font-medium text-[#31536b]">{{ rule.ruleName }}</div>
            <div class="mt-0.5 text-[8px] text-[#93a1ae]">
              {{ rule.updatedBy || '未变更' }}<span v-if="rule.updatedAt"> · {{ rule.updatedAt }}</span>
            </div>
          </div>
          <label class="flex items-center gap-1.5 text-[9px] text-[#536b7e]">
            <input v-model="rule.enabled" type="checkbox" :data-testid="`quality-enabled-${rule.ruleCode}`" />
            启用
          </label>
          <input
            v-model="rule.params"
            class="h-7 w-[180px] rounded border border-[#d7e3ed] bg-white px-2 text-[9px] outline-none"
            :data-testid="`quality-params-${rule.ruleCode}`"
            placeholder="如 {&quot;min&quot;:1,&quot;max&quot;:100}"
          />
          <button
            class="h-7 rounded bg-[#e9f3fc] px-2.5 text-[9px] font-medium text-[#135d99] hover:bg-[#dceefa]"
            type="button"
            :data-testid="`quality-save-${rule.ruleCode}`"
            @click="saveRule(rule)"
          >
            保存
          </button>
        </div>
      </div>
      <p v-else class="py-5 text-center text-[9px] text-[#93a1af]">暂无清洗规则（需初始化内置规则）</p>
    </article>

    <article class="mt-4 overflow-hidden rounded-md border border-[#dbe5ef] bg-white">
      <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] px-4 py-3">
        <h3 class="text-[13px] font-semibold text-[#17344f]">质量处理台账</h3>
        <div class="flex items-center gap-2">
          <input
            v-model="batchId"
            class="h-7 w-[180px] rounded border border-[#d7e3ed] bg-white px-2 text-[9px] outline-none"
            data-testid="ledger-batch-id"
            placeholder="批次编码（可空=全部）"
          />
          <button class="h-7 rounded bg-[#0f5b95] px-3 text-[9px] font-medium text-white hover:bg-[#0b4b7c]" type="button" data-testid="ledger-query" @click="queryLedger">查询</button>
        </div>
      </div>
      <p v-if="ledgerMessage" class="mx-4 mt-2 rounded-sm border border-[#f0c8bf] bg-[#fff4f1] px-2.5 py-1.5 text-[9px] text-[#a8382f]" data-testid="ledger-message">{{ ledgerMessage }}</p>

      <div v-if="ledger.length" class="overflow-x-auto" data-testid="ledger-table">
        <table class="w-full min-w-[760px] border-collapse text-left">
          <thead class="bg-[#f7f9fb] text-[9px] text-[#718396]">
            <tr>
              <th class="px-4 py-2 font-medium">批次</th>
              <th class="px-3 py-2 font-medium">问题类型</th>
              <th class="px-3 py-2 font-medium">数据量</th>
              <th class="px-3 py-2 font-medium">处理动作</th>
              <th class="px-3 py-2 font-medium">规则</th>
              <th class="px-3 py-2 font-medium">处理人</th>
              <th class="px-4 py-2 font-medium">处理时间</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-[#edf2f6] text-[9.5px] text-[#455b6f]">
            <tr v-for="row in ledger" :key="row.id" class="hover:bg-[#fafcfe]">
              <td class="px-4 py-2">{{ row.importTaskCode }}</td>
              <td class="px-3 py-2">{{ row.issueType }}</td>
              <td class="num px-3 py-2">{{ row.recordCount }}</td>
              <td class="px-3 py-2">{{ row.action }}</td>
              <td class="px-3 py-2">{{ row.ruleCode || '—' }}</td>
              <td class="px-3 py-2">{{ row.handledBy }}</td>
              <td class="px-4 py-2">{{ row.handledAt }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-else class="py-5 text-center text-[9px] text-[#93a1af]" data-testid="ledger-empty">暂无台账记录</p>
      <div v-if="ledgerTotal > 0" class="border-t border-[#edf2f7] px-4 py-2 text-[8.5px] text-[#93a1af]">共 {{ ledgerTotal }} 条</div>
    </article>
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
