<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { fetchBrandStats } from '../api/brand'
import { useAsyncState } from '../composables/useAsyncState'
import { useAuthStore } from '../stores/auth'
import { ApiError } from '../types/api'

/**
 * 登录页：品牌信息 + 三统计指标（实时联动）+ 账号登录。
 * Implements: spec.md#REQ-01/REQ-28、AC-01、AC-02、AC-33；plan.md#3.1 路由表（/login 公开）。
 */

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()

const { data: stats, error: statsError, run: loadStats } = useAsyncState(fetchBrandStats)
void loadStats()

function formatNumber(value: number | undefined): string {
  return value === undefined ? '—' : value.toLocaleString('zh-CN')
}

const jobDemandText = computed(() => formatNumber(stats.value?.jobDemand))
const skillTagsText = computed(() => formatNumber(stats.value?.skillTags))
const enterprisesText = computed(() => formatNumber(stats.value?.enterprises))
const citiesText = computed(() => (stats.value === null ? '—' : String(stats.value.cities)))
const recordsText = computed(() => formatNumber(stats.value?.records))

const form = reactive({ account: '', password: '', rememberMe: false })
const submitting = ref(false)
const loginError = ref('')

async function submit(): Promise<void> {
  if (submitting.value) {
    return
  }
  submitting.value = true
  loginError.value = ''
  try {
    const landing = await authStore.login({
      account: form.account,
      password: form.password,
      rememberMe: form.rememberMe
    })
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : landing
    await router.push(redirect)
  } catch (error) {
    loginError.value = error instanceof ApiError ? error.message : '登录失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="login">
    <section class="login__brand">
      <div class="brand__icon" data-testid="brand-icon" aria-hidden="true">
        <svg viewBox="0 0 48 48" role="img" focusable="false">
          <path
            d="M24 4 42 13v14c0 9.4-7.6 15.9-18 19C13.6 42.9 6 36.4 6 27V13L24 4Z"
            fill="none"
            stroke="currentColor"
            stroke-width="2"
          />
          <path d="M16 25l5.5 5.5L33 19" fill="none" stroke="currentColor" stroke-width="3" />
        </svg>
      </div>

      <p class="brand__badge">2026 产业人才智库</p>
      <h1 class="brand__title">产业数据库与人才需求预测系统</h1>
      <p class="brand__slogan">聚焦长三角软件与信息技术产业</p>
      <p class="brand__coverage" data-testid="coverage">
        覆盖 <strong>{{ citiesText }}</strong> 城 · 约 <strong>{{ enterprisesText }}</strong> 家企业 · 约
        <strong>{{ recordsText }}</strong> 条招聘记录
      </p>

      <div class="brand__stats">
        <div class="stat" data-testid="stat-job-demand">
          <span class="stat__label">岗位需求数</span>
          <strong class="stat__value">{{ jobDemandText }}</strong>
        </div>
        <div class="stat" data-testid="stat-skill-tags">
          <span class="stat__label">技能标签数</span>
          <strong class="stat__value">{{ skillTagsText }}</strong>
        </div>
        <div class="stat" data-testid="stat-enterprises">
          <span class="stat__label">覆盖企业数</span>
          <strong class="stat__value">{{ enterprisesText }}</strong>
        </div>
      </div>

      <p v-if="statsError" class="brand__error" data-testid="brand-error" role="alert">
        品牌统计加载失败：{{ statsError.message }}
        <span v-if="statsError.traceId">（traceId：{{ statsError.traceId }}）</span>
      </p>

      <footer class="brand__signature">
        <span>南京工业职业技术大学・计算机与软件学院</span>
        <span>人工智能学院・产业人才项目组</span>
      </footer>
    </section>

    <section class="login__panel">
      <h2 class="panel__title">账号登录</h2>
      <form class="panel__form" @submit.prevent="submit">
        <label class="field">
          <span class="field__label">登录账号</span>
          <input
            v-model="form.account"
            data-testid="account"
            name="account"
            autocomplete="username"
            required
          />
        </label>
        <label class="field">
          <span class="field__label">密码</span>
          <input
            v-model="form.password"
            data-testid="password"
            name="password"
            type="password"
            autocomplete="current-password"
            required
          />
        </label>
        <label class="field field--inline">
          <input v-model="form.rememberMe" type="checkbox" />
          <span>记住我</span>
        </label>

        <p v-if="loginError" class="panel__error" data-testid="login-error" role="alert">
          {{ loginError }}
        </p>

        <button class="panel__submit" type="submit" :disabled="submitting">
          {{ submitting ? '登录中…' : '登录' }}
        </button>
      </form>
    </section>
  </div>
</template>

<style scoped>
.login {
  display: grid;
  grid-template-columns: 1.2fr 0.8fr;
  gap: 32px;
  min-height: 100vh;
  padding: 48px;
  background:
    radial-gradient(circle at 20% 20%, rgba(77, 163, 255, 0.16), transparent 45%),
    var(--color-bg, #0b1220);
  color: var(--color-text, #e6edf7);
}

.login__brand {
  display: flex;
  flex-direction: column;
  justify-content: center;
  max-width: 640px;
}

.brand__icon {
  width: 56px;
  height: 56px;
  margin-bottom: 20px;
  color: var(--color-accent, #4da3ff);
}

.brand__icon svg {
  width: 100%;
  height: 100%;
}

.brand__badge {
  display: inline-block;
  align-self: flex-start;
  margin: 0 0 12px;
  padding: 4px 10px;
  border: 1px solid rgba(77, 163, 255, 0.5);
  border-radius: 999px;
  font-size: 12px;
  color: var(--color-accent, #4da3ff);
}

.brand__title {
  margin: 0 0 12px;
  font-size: 32px;
  line-height: 1.3;
}

.brand__slogan {
  margin: 0 0 12px;
  font-size: 16px;
  color: var(--color-text-muted, #a9b7cc);
}

.brand__coverage {
  margin: 0 0 28px;
  font-size: 14px;
  color: var(--color-text-muted, #a9b7cc);
}

.brand__coverage strong {
  color: var(--color-text, #e6edf7);
}

.brand__stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.stat {
  padding: 16px;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 10px;
  background: rgba(16, 26, 46, 0.75);
}

.stat__label {
  display: block;
  margin-bottom: 8px;
  font-size: 13px;
  color: var(--color-text-muted, #a9b7cc);
}

.stat__value {
  font-size: 24px;
  color: var(--color-accent, #4da3ff);
}

.brand__error {
  margin: 16px 0 0;
  color: #ff8f8f;
}

.brand__signature {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-top: 32px;
  font-size: 13px;
  color: var(--color-text-muted, #a9b7cc);
}

.login__panel {
  align-self: center;
  padding: 32px;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 12px;
  background: rgba(16, 26, 46, 0.85);
}

.panel__title {
  margin: 0 0 24px;
  font-size: 20px;
}

.panel__form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.field--inline {
  flex-direction: row;
  align-items: center;
  gap: 8px;
  color: var(--color-text-muted, #a9b7cc);
}

.field__label {
  font-size: 13px;
  color: var(--color-text-muted, #a9b7cc);
}

.field input:not([type='checkbox']) {
  padding: 10px 12px;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 6px;
  background: var(--color-bg, #0b1220);
  color: var(--color-text, #e6edf7);
}

.field input:focus {
  border-color: var(--color-accent, #4da3ff);
  outline: none;
}

.panel__error {
  margin: 0;
  color: #ff8f8f;
}

.panel__submit {
  padding: 10px 16px;
  border: none;
  border-radius: 6px;
  background: var(--color-accent, #4da3ff);
  color: #04101f;
  font-weight: 600;
  cursor: pointer;
}

.panel__submit:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

@media (max-width: 960px) {
  .login {
    grid-template-columns: 1fr;
    padding: 24px;
  }
}
</style>
