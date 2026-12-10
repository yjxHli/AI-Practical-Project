<script setup lang="ts">
import { computed, ref } from 'vue'
import { fetchAccountOverview } from '../../api/accounts'
import { fetchPermissionMatrix } from '../../api/permission'
import { useAsyncState } from '../../composables/useAsyncState'

/**
 * 权限矩阵只读视图 + 账号概览卡。
 * Implements: spec.md#REQ-63、AC-75、REQ-64、AC-76；
 * plan.md#3.2 /admin/permission-matrix、/admin/accounts/overview（矩阵无维护入口）。
 */

/** showOverview=false 时仅渲染权限矩阵，供系统管理页避免与角色分布卡重复。 */
const props = withDefaults(defineProps<{ showOverview?: boolean }>(), { showOverview: true })

const { data: matrix, error: matrixError, run: loadMatrix } = useAsyncState(fetchPermissionMatrix)
const { data: overview, error: overviewError, run: loadOverview } = useAsyncState(fetchAccountOverview)

void loadMatrix()
if (props.showOverview) {
  void loadOverview()
}

const fullVisible = ref(false)

/** 摘要卡展示的 4 个代表角色（与后端角色编码一致）。 */
const SUMMARY_ROLE_CODES = ['MAJOR_LEADER', 'TEACHER', 'DATA_ANALYST', 'AUDITOR']

/** 摘要卡展示的 6 个权限项（标签与后端权限点一致）。 */
const SUMMARY_LABELS = ['账号管理', '数据导入', '标签维护', '建议审阅确认', '报告编制', '报告审阅']

const summaryRoles = computed(() =>
  SUMMARY_ROLE_CODES.map((code) => ({
    code,
    name: matrix.value?.roles.find((role) => role.code === code)?.name ?? code
  }))
)

const summaryRows = computed(() =>
  SUMMARY_LABELS.map((label) => {
    const row = matrix.value?.permissions.find((item) => item.label === label)
    return {
      label,
      grants: SUMMARY_ROLE_CODES.map((code) => {
        const index = matrix.value?.roles.findIndex((role) => role.code === code) ?? -1
        return index >= 0 ? Boolean(row?.grants[index]) : false
      })
    }
  })
)
</script>

<template>
  <section>
    <section v-if="showOverview && overview" class="mb-3 grid grid-cols-3 gap-2" data-testid="account-overview">
      <article class="rounded-sm border border-[#e1eaf2] bg-[#f9fbfd] p-2.5" data-testid="overview-total">
        <span class="text-[8px] text-[#8797a6]">账号总数</span>
        <strong class="num mt-1 block text-[15px] font-semibold text-[#26455d]">{{ overview.totalAccounts }}</strong>
      </article>
      <article class="rounded-sm border border-[#e1eaf2] bg-[#f9fbfd] p-2.5" data-testid="overview-online">
        <span class="text-[8px] text-[#8797a6]">今日在线</span>
        <strong class="num mt-1 block text-[15px] font-semibold text-[#16815b]">{{ overview.onlineToday }}</strong>
      </article>
      <article class="rounded-sm border border-[#e1eaf2] bg-[#f9fbfd] p-2.5">
        <span class="text-[8px] text-[#8797a6]">角色分布</span>
        <ul class="mt-1 flex flex-wrap gap-x-2 gap-y-0.5 text-[8px] text-[#637f93]" data-testid="role-distribution">
          <li v-for="item in overview.roleDistribution" :key="item.roleCode">
            {{ item.roleName }} {{ item.count }}
          </li>
        </ul>
      </article>
    </section>

    <p
      v-if="overviewError"
      class="mb-3 rounded-sm border border-[#efc7c3] bg-[#fdf4f3] px-3 py-2 text-[9px] text-[#a8382f]"
      data-testid="overview-error"
      role="alert"
    >
      账号概览加载失败：{{ overviewError.message }}
      <span v-if="overviewError.traceId">（traceId：{{ overviewError.traceId }}）</span>
    </p>

    <div class="flex items-center gap-2">
      <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
      <h3 class="text-[13px] font-semibold text-[#17344f]">权限矩阵</h3>
    </div>

    <p
      v-if="matrixError"
      class="mt-3 rounded-sm border border-[#efc7c3] bg-[#fdf4f3] px-3 py-2 text-[9px] text-[#a8382f]"
      data-testid="matrix-error"
      role="alert"
    >
      权限矩阵加载失败：{{ matrixError.message }}
      <span v-if="matrixError.traceId">（traceId：{{ matrixError.traceId }}）</span>
    </p>

    <div class="mt-3 overflow-x-auto">
      <table class="w-full min-w-[360px] text-left">
        <thead>
          <tr class="text-[7.5px] text-[#8a99a7]">
            <th class="pb-2 font-normal">权限项</th>
            <th v-for="role in summaryRoles" :key="role.code" class="pb-2 text-center font-normal">{{ role.name }}</th>
          </tr>
        </thead>
        <tbody class="divide-y divide-[#f0f4f7] text-[8px] text-[#637b8e]">
          <tr v-for="row in summaryRows" :key="row.label">
            <td class="py-1.5">{{ row.label }}</td>
            <td
              v-for="(granted, index) in row.grants"
              :key="index"
              class="text-center"
              :class="granted ? 'text-[#1a7d5b]' : 'text-[#c4ced7]'"
            >
              {{ granted ? '✓' : '—' }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <button
      class="mt-3 flex h-7 w-full items-center justify-center gap-1 rounded border border-[#d1dfea] bg-[#f9fbfd] text-[9px] text-[#346684] hover:bg-[#f2f8fc]"
      type="button"
      data-testid="open-permission-matrix"
      @click="fullVisible = true"
    >
      查看完整权限配置
    </button>

    <p class="mt-2 text-[8px] leading-4 text-[#8192a1]" data-testid="placeholder-note">
      17 项权限点 × 七类角色；权限点与角色授权为系统内置固定配置，无维护入口。任务调度、备份恢复为占位权限点，本期无功能入口。
    </p>

    <div v-show="fullVisible" class="fixed inset-0 z-50 flex items-center justify-center bg-[#0b2238]/40 p-6">
      <div class="w-full max-w-[820px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">完整权限配置</h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">RBAC 角色—权限点矩阵；审计员为只读定位，实际写操作以页面门禁为准</p>
          </div>
          <button class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]" type="button" aria-label="关闭" @click="fullVisible = false">
            <svg class="ic text-[19px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <div class="max-h-[62vh] overflow-auto">
          <table class="w-full min-w-[760px] border-collapse text-left" data-testid="permission-matrix">
            <thead class="sticky top-0 bg-[#f7f9fb] text-[9px] text-[#718396]">
              <tr>
                <th class="px-4 py-2.5 font-medium">权限项</th>
                <th v-for="role in matrix?.roles ?? []" :key="role.code" class="px-2 py-2.5 text-center font-medium">
                  {{ role.name }}
                </th>
              </tr>
            </thead>
            <tbody class="divide-y divide-[#edf2f6] text-[9.5px] text-[#455b6f]">
              <tr v-for="row in matrix?.permissions ?? []" :key="row.code" :data-testid="`permission-row-${row.code}`">
                <th scope="row" class="px-4 py-2 text-left font-medium text-[#2f4b62]">
                  {{ row.label }}
                  <span v-if="row.code === 'TASK_SCHEDULE' || row.code === 'BACKUP_RESTORE'" class="ml-1 text-[8px] font-normal text-[#9aa8b5]">（占位）</span>
                </th>
                <td
                  v-for="(role, index) in matrix?.roles ?? []"
                  :key="role.code"
                  class="text-center"
                  :class="row.grants[index] ? 'text-[#1a7d5b]' : 'text-[#c4ced7]'"
                  :data-testid="`grant-${row.code}-${role.code}`"
                >
                  {{ row.grants[index] ? '✓' : '—' }}
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="flex items-center justify-between border-t border-[#edf2f7] px-5 py-2.5 text-[8.5px] text-[#93a1af]">
          <span>✓ 可见/可操作 · — 不可见 · 审计员在所有可见页面为只读</span>
          <button class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284] hover:bg-[#f7fafc]" type="button" @click="fullVisible = false">
            关闭
          </button>
        </div>
      </div>
    </div>
  </section>
</template>
