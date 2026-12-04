import { createRouter, createWebHistory } from 'vue-router'
import MainLayout from '../layouts/MainLayout.vue'
import AnalysisView from '../views/AnalysisView.vue'
import AdminView from '../views/AdminView.vue'
import CoursesView from '../views/CoursesView.vue'
import DashboardView from '../views/DashboardView.vue'
import DataQualityView from '../views/DataQualityView.vue'
import ImportView from '../views/ImportView.vue'
import LoginView from '../views/LoginView.vue'
import ReportsView from '../views/ReportsView.vue'
import SuggestionsView from '../views/SuggestionsView.vue'
import { canAccessRoute } from '../composables/usePermission'
import { useAuthStore } from '../stores/auth'
import { createAuthGuard } from './guard'

/**
 * 路由表与登录守卫骨架。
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
        { path: 'dashboard', name: 'dashboard', component: DashboardView, meta: { title: '产业数据看板' } },
        { path: 'analysis', name: 'analysis', component: AnalysisView, meta: { title: '岗位与技能分析' } },
        { path: 'import', name: 'import', component: ImportView, meta: { title: '数据导入与分析' } },
        { path: 'data-quality', name: 'data-quality', component: DataQualityView, meta: { title: '数据质量管理' } },
        { path: 'admin', name: 'admin', component: AdminView, meta: { title: '系统管理' } },
        { path: 'courses', name: 'courses', component: CoursesView, meta: { title: '课程与技能点' } },
        { path: 'suggestions', name: 'suggestions', component: SuggestionsView, meta: { title: '专业调整建议' } },
        { path: 'reports', name: 'reports', component: ReportsView, meta: { title: '报告与成果' } }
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
