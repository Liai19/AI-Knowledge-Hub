import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'
import LayoutView from '@/layout/LayoutView.vue'
import LoginView from '@/views/login/LoginView.vue'
import RegisterView from '@/views/register/RegisterView.vue'
import DashboardView from '@/views/dashboard/DashboardView.vue'
import KnowledgeListView from '@/views/knowledge/KnowledgeListView.vue'
import DocumentListView from '@/views/documents/DocumentListView.vue'
import SearchView from '@/views/search/SearchView.vue'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: LoginView,
    meta: { title: '登录', public: true },
  },
  {
    path: '/register',
    name: 'register',
    component: RegisterView,
    meta: { title: '注册', public: true },
  },
  {
    path: '/',
    component: LayoutView,
    children: [
      { path: '', redirect: '/dashboard' },
      {
        path: 'dashboard',
        name: 'dashboard',
        component: DashboardView,
        meta: { title: '仪表盘', requiresAuth: true },
      },
      {
        path: 'knowledge',
        name: 'knowledge',
        component: KnowledgeListView,
        meta: { title: '知识库', requiresAuth: true },
      },
      {
        path: 'knowledge/:id/documents',
        name: 'documents',
        component: DocumentListView,
        meta: { title: '文档管理', requiresAuth: true },
      },
      {
        path: 'search',
        name: 'search',
        component: SearchView,
        meta: { title: '向量检索', requiresAuth: true },
      },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

// 路由守卫：未登录访问受保护页面 → 登录页；已登录访问登录/注册页 → 仪表盘
router.beforeEach((to) => {
  const userStore = useUserStore()
  if (to.meta.public && userStore.isLoggedIn) {
    return { path: '/dashboard' }
  }
  if (!to.meta.public && !userStore.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  return true
})

router.afterEach((to) => {
  document.title = to.meta?.title ? `${to.meta.title} - AI Knowledge Hub` : 'AI Knowledge Hub'
})

export default router
