<script setup lang="ts">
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
</script>

<template>
  <section class="permission-panel">
    <section v-if="showOverview && overview" class="overview" data-testid="account-overview">
      <article class="overview__card" data-testid="overview-total">
        <span class="overview__label">账号总数</span>
        <strong class="overview__value">{{ overview.totalAccounts }}</strong>
      </article>
      <article class="overview__card" data-testid="overview-online">
        <span class="overview__label">今日在线</span>
        <strong class="overview__value">{{ overview.onlineToday }}</strong>
      </article>
      <article class="overview__card overview__card--wide">
        <span class="overview__label">角色分布</span>
        <ul class="overview__roles" data-testid="role-distribution">
          <li v-for="item in overview.roleDistribution" :key="item.roleCode">
            {{ item.roleName }}：{{ item.count }}
          </li>
        </ul>
      </article>
    </section>

    <p
      v-if="overviewError"
      class="panel__error"
      data-testid="overview-error"
      role="alert"
    >
      账号概览加载失败：{{ overviewError.message }}
      <span v-if="overviewError.traceId">（traceId：{{ overviewError.traceId }}）</span>
    </p>

    <header class="panel__header">
      <h2 class="panel__title">权限矩阵（只读）</h2>
      <p class="panel__note" data-testid="placeholder-note">
        17 项权限点 × 六类角色；权限点与角色授权为系统内置固定配置，无维护入口。任务调度、备份恢复为占位权限点，本期无功能入口。
      </p>
    </header>

    <p v-if="matrixError" class="panel__error" data-testid="matrix-error" role="alert">
      权限矩阵加载失败：{{ matrixError.message }}
      <span v-if="matrixError.traceId">（traceId：{{ matrixError.traceId }}）</span>
    </p>

    <div v-if="matrix" class="matrix-wrapper" data-testid="permission-matrix">
      <table class="matrix">
        <thead>
          <tr>
            <th class="matrix__corner">权限点</th>
            <th v-for="role in matrix.roles" :key="role.code">{{ role.name }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in matrix.permissions" :key="row.code" :data-testid="`permission-row-${row.code}`">
            <th scope="row">{{ row.label }}</th>
            <td
              v-for="(role, index) in matrix.roles"
              :key="role.code"
              :data-testid="`grant-${row.code}-${role.code}`"
              :class="row.grants[index] ? 'matrix__granted' : 'matrix__denied'"
            >
              {{ row.grants[index] ? '✓' : '—' }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<style scoped>
.permission-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.overview {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.overview__card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 16px;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 8px;
  background: rgba(16, 26, 46, 0.75);
}

.overview__card--wide {
  grid-column: span 1;
}

.overview__label {
  font-size: 13px;
  color: var(--color-text-muted, #a9b7cc);
}

.overview__value {
  font-size: 24px;
  color: var(--color-accent, #4da3ff);
}

.overview__roles {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  margin: 0;
  padding: 0;
  list-style: none;
  font-size: 13px;
}

.panel__header {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.panel__title {
  margin: 0;
  font-size: 18px;
}

.panel__note {
  margin: 0;
  font-size: 12px;
  color: var(--color-text-muted, #a9b7cc);
}

.panel__error {
  margin: 0;
  padding: 10px 12px;
  border-radius: 6px;
  background: rgba(255, 107, 107, 0.12);
  color: #ff8f8f;
  font-size: 13px;
}

.matrix-wrapper {
  overflow-x: auto;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 8px;
}

.matrix {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.matrix th,
.matrix td {
  padding: 9px 10px;
  border-bottom: 1px solid var(--color-border, #1e2c47);
  text-align: center;
  white-space: nowrap;
}

.matrix th[scope='row'],
.matrix__corner {
  text-align: left;
  font-weight: 500;
  color: var(--color-text, #e6edf7);
}

.matrix thead th {
  color: var(--color-text-muted, #a9b7cc);
  font-weight: 500;
}

.matrix__granted {
  color: var(--color-accent, #4da3ff);
  font-weight: 600;
}

.matrix__denied {
  color: #55647e;
}

@media (max-width: 960px) {
  .overview {
    grid-template-columns: 1fr;
  }
}
</style>
