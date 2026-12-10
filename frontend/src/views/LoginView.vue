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
const passwordVisible = ref(false)

function togglePassword(): void {
  passwordVisible.value = !passwordVisible.value
}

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
  <div class="flex min-h-screen w-full bg-[#f3f6fa]">
    <section class="relative hidden w-[46%] shrink-0 flex-col justify-between overflow-hidden bg-[#0b355f] p-12 text-white lg:flex">
      <div class="glow-1 -left-24 -top-24"></div>
      <div class="glow-2 -bottom-20 -right-16"></div>
      <div class="brand-grid pointer-events-none absolute inset-0 opacity-70"></div>

      <div class="fade-up relative z-10 flex items-center gap-3">
        <div class="grid h-11 w-11 place-items-center rounded-md border border-white/15 bg-white/10" data-testid="brand-icon" aria-hidden="true">
          <svg class="ic text-[26px] text-[#81c7ff]"><use href="#i-buildings-3-bold-duotone" /></svg>
        </div>
        <div>
          <div class="text-[16px] font-semibold tracking-wide">产业人才智库</div>
          <div class="mt-0.5 text-[10px] tracking-[0.2em] text-[#8fb4d4]">DATA · TALENT · FORECAST</div>
        </div>
      </div>

      <div class="relative z-10 fade-up delay-1">
        <div class="inline-flex items-center gap-2 rounded-full border border-white/15 bg-white/[0.06] px-3 py-1 text-[11px] text-[#bfe0ff]">
          <svg class="ic text-[13px] text-[#7ee2b8]" aria-hidden="true"><use href="#i-shield-check-bold-duotone" /></svg>
          南京工业职业技术大学 · 计算机与软件学院
        </div>
        <h1 class="mt-6 text-[40px] font-semibold leading-[1.25] tracking-tight text-white">
          产业数据库与<br />人才需求预测系统
        </h1>
        <p class="mt-4 max-w-[420px] text-[14px] leading-7 text-[#a9c5de]" data-testid="coverage">
          聚焦长三角软件与信息技术产业，覆盖 <span class="num">{{ citiesText }}</span> 城、<span class="num">{{ enterprisesText }}</span> 家企业与 <span class="num">{{ recordsText }}</span> 条招聘记录，为专业建设与人才培养提供数据驱动的决策依据。
        </p>

        <div class="mt-10 grid max-w-[440px] grid-cols-3 gap-3">
          <div class="rounded-md border border-white/10 bg-white/[0.05] p-3.5 backdrop-blur-sm">
            <div class="flex items-center gap-1.5 text-[10px] text-[#8fb4d4]">
              <svg class="ic text-[12px] text-[#8fd0ff]" aria-hidden="true"><use href="#i-case-minimalistic-bold-duotone" /></svg>
              岗位需求
            </div>
            <div class="num mt-1.5 text-[22px] font-semibold text-white" data-testid="stat-job-demand">{{ jobDemandText }}</div>
          </div>
          <div class="rounded-md border border-white/10 bg-white/[0.05] p-3.5 backdrop-blur-sm">
            <div class="flex items-center gap-1.5 text-[10px] text-[#8fb4d4]">
              <svg class="ic text-[12px] text-[#b39dff]" aria-hidden="true"><use href="#i-medal-ribbons-star-bold-duotone" /></svg>
              技能标签
            </div>
            <div class="num mt-1.5 text-[22px] font-semibold text-white" data-testid="stat-skill-tags">{{ skillTagsText }}</div>
          </div>
          <div class="rounded-md border border-white/10 bg-white/[0.05] p-3.5 backdrop-blur-sm">
            <div class="flex items-center gap-1.5 text-[10px] text-[#8fb4d4]">
              <svg class="ic text-[12px] text-[#7ee2b8]" aria-hidden="true"><use href="#i-buildings-2-bold-duotone" /></svg>
              覆盖企业
            </div>
            <div class="num mt-1.5 text-[22px] font-semibold text-white" data-testid="stat-enterprises">{{ enterprisesText }}</div>
            <div class="mt-1 text-[10px] text-[#9fb6cc]"><span class="num">{{ citiesText }}</span> 城</div>
          </div>
        </div>

        <p v-if="statsError" class="mt-4 rounded-sm border border-[#efc7c3] bg-[#fdf4f3] px-3 py-2 text-[11px] leading-5 text-[#f2c7c2]" data-testid="brand-error" role="alert">
          品牌统计加载失败：{{ statsError.message }}
          <span v-if="statsError.traceId">（traceId：{{ statsError.traceId }}）</span>
        </p>
      </div>

      <div class="fade-up delay-2 relative z-10 flex items-center justify-between text-[11px] text-[#6f93b3]">
        <div>© 2026 产业人才智库</div>
      </div>
    </section>

    <section class="relative flex w-full flex-col items-center justify-center bg-[#f3f6fa] px-6 lg:w-[54%]">
      <div class="absolute left-6 top-6 flex items-center gap-2.5 lg:hidden">
        <div class="grid h-9 w-9 place-items-center rounded-md bg-[#0b355f]">
          <svg class="ic text-[20px] text-[#81c7ff]" aria-hidden="true"><use href="#i-buildings-3-bold-duotone" /></svg>
        </div>
        <div>
          <div class="text-[13px] font-semibold text-[#0b355f]">产业人才智库</div>
          <div class="text-[9px] tracking-[0.16em] text-[#6f93b3]">DATA · TALENT · FORECAST</div>
        </div>
      </div>

      <div class="fade-up delay-3 w-full max-w-[400px]">
        <div class="mb-8">
          <h2 class="text-[28px] font-semibold tracking-tight text-[#112a45]">欢迎登录</h2>
          <p class="mt-2 text-[13px] text-[#6a7d90]">产业数据库与人才需求预测系统 · 请输入您的账号信息</p>
        </div>

        <form class="space-y-4" @submit.prevent="submit">
          <div>
            <label class="mb-1.5 block text-[12px] font-medium text-[#3d5d7c]" for="login-account">账号</label>
            <div class="field flex h-11 items-center gap-2.5 rounded-md border border-[#d8e2ed] bg-white px-3.5 transition-all">
              <svg class="ic text-[18px] text-[#8191a3]" aria-hidden="true"><use href="#i-user-circle-linear" /></svg>
              <input
                id="login-account"
                v-model="form.account"
                class="w-full bg-transparent text-[13px] text-[#122d49] outline-none placeholder:text-[#9eabb9]"
                data-testid="account"
                name="account"
                autocomplete="username"
                placeholder="请输入账号"
                type="text"
                required
              />
            </div>
          </div>
          <div>
            <label class="mb-1.5 block text-[12px] font-medium text-[#3d5d7c]" for="login-password">密码</label>
            <div class="field flex h-11 items-center gap-2.5 rounded-md border border-[#d8e2ed] bg-white px-3.5 transition-all">
              <svg class="ic text-[18px] text-[#8191a3]" aria-hidden="true"><use href="#i-lock-password-linear" /></svg>
              <input
                id="login-password"
                v-model="form.password"
                class="w-full bg-transparent text-[13px] text-[#122d49] outline-none placeholder:text-[#9eabb9]"
                data-testid="password"
                name="password"
                :type="passwordVisible ? 'text' : 'password'"
                autocomplete="current-password"
                placeholder="请输入密码"
                required
              />
              <button
                class="text-[#8191a3] hover:text-[#3d5d7c]"
                type="button"
                aria-label="显示/隐藏密码"
                data-testid="password-toggle"
                @click="togglePassword"
              >
                <svg class="ic text-[18px]" aria-hidden="true"><use href="#i-eye-linear" /></svg>
              </button>
            </div>
          </div>

          <div class="flex items-center justify-between pt-1">
            <label class="flex cursor-pointer select-none items-center gap-2 text-[12px] text-[#54677b]">
              <input id="login-remember" v-model="form.rememberMe" class="peer sr-only" type="checkbox" />
              <span class="grid h-[18px] w-[18px] place-items-center rounded-[4px] border border-[#c9d5e2] bg-white transition-all peer-checked:border-[#0d5596] peer-checked:bg-[#0d5596]">
                <svg class="ic text-[12px] text-white opacity-0 peer-checked:opacity-100" aria-hidden="true"><use href="#i-check-bold" /></svg>
              </span>
              记住我
            </label>
            <span class="text-[12px] font-medium text-[#1d659c]">忘记密码？</span>
          </div>

          <p v-if="loginError" class="rounded-sm border border-[#efc7c3] bg-[#fdf4f3] px-3 py-2 text-[11px] leading-5 text-[#a8382f]" data-testid="login-error" role="alert">
            {{ loginError }}
          </p>

          <button
            class="group mt-2 flex h-11 w-full items-center justify-center gap-2 rounded-md bg-[#0d5596] text-[13px] font-medium text-white shadow-[0_2px_6px_rgba(13,85,150,0.25)] transition-all hover:bg-[#0a467d] active:scale-[0.99] disabled:opacity-60"
            type="submit"
            :disabled="submitting"
          >
            {{ submitting ? '登录中…' : '登 录' }}
            <svg class="ic text-[15px] transition-transform group-hover:translate-x-0.5" aria-hidden="true"><use href="#i-arrow-right-linear" /></svg>
          </button>
        </form>

        <div class="mt-6 rounded-md border border-[#dbe5ef] bg-white/70 px-3.5 py-3 text-[10px] leading-5 text-[#6a7d90]">
          <div class="mb-1 font-medium text-[#3d5d7c]">登录说明</div>
          <div class="grid grid-cols-2 gap-x-3">
            <span>账号由系统管理员统一分配</span>
            <span>连续 5 次失败将锁定账号</span>
            <span>首次登录请及时修改初始密码</span>
            <span>忘记密码请联系系统管理员</span>
          </div>
        </div>

        <div class="mt-10 text-center text-[11px] text-[#96a5b5]">
          南京工业职业技术大学 · 计算机与软件学院<br />
          人工智能学院 · 产业人才智库项目组
        </div>
      </div>
    </section>
  </div>
</template>
