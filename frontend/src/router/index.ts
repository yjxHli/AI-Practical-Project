import { createRouter, createWebHistory } from 'vue-router'
import MainLayout from '../layouts/MainLayout.vue'
import LoginView from '../views/LoginView.vue'
import { canAccessRoute } from '../composables/usePermission'
import { useAuthStore } from '../stores/auth'
import { createAuthGuard } from './guard'

/**
 * 路由表与登录守卫骨架；业务页面按路由动态 import 拆分主包。
 * Implements: plan.md#3.1 路由与页面模块（login/dashboard/analysis/import/data-quality/admin/courses/suggestions/reports）
 */

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: LoginView,
      meta: { public: true, title: '登录' }
    },
    {
      path: '/',
      component: MainLayout,
      children: [
        { path: '', redirect: '/dashboard' },
        { path: 'dashboard', name: 'dashboard', component: () => import('../views/DashboardView.vue'), meta: { title: '产业数据看板' } },
        { path: 'analysis', name: 'analysis', component: () => import('../views/AnalysisView.vue'), meta: { title: '岗位与技能分析' } },
        { path: 'import', name: 'import', component: () => import('../views/ImportView.vue'), meta: { title: '数据导入与分析' } },
        { path: 'data-quality', name: 'data-quality', component: () => import('../views/DataQualityView.vue'), meta: { title: '数据质量管理' } },
        { path: 'collect', name: 'collect', component: () => import('../views/CollectView.vue'), meta: { title: '数据采集与补录' } },
        { path: 'params', name: 'params', component: () => import('../views/ParamsView.vue'), meta: { title: '参数配置' } },
        { path: 'review', name: 'review', component: () => import('../views/ReviewView.vue'), meta: { title: '关键操作复核' } },
        { path: 'admin', name: 'admin', component: () => import('../views/AdminView.vue'), meta: { title: '系统管理' } },
        { path: 'courses', name: 'courses', component: () => import('../views/CoursesView.vue'), meta: { title: '课程与技能点' } },
        { path: 'suggestions', name: 'suggestions', component: () => import('../views/SuggestionsView.vue'), meta: { title: '专业调整建议' } },
        { path: 'reports', name: 'reports', component: () => import('../views/ReportsView.vue'), meta: { title: '报告与成果' } }
      ]
    },
    { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
  ]
})

router.beforeEach(
  createAuthGuard(
    () => useAuthStore().isAuthenticated,
    (to) =>
      canAccessRoute(to.path, {
        role: useAuthStore().user?.role,
        permissions: useAuthStore().permissions
      })
  )
)

export default router
