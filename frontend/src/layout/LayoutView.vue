<script setup>
import { onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const menuItems = [
  { path: '/dashboard', label: '仪表盘', icon: 'Odometer' },
  { path: '/knowledge', label: '知识库', icon: 'FolderOpened', disabled: true },
  { path: '/documents', label: '文档', icon: 'Document', disabled: true },
  { path: '/chat', label: 'AI 对话', icon: 'ChatDotRound', disabled: true },
  { path: '/admin', label: '管理后台', icon: 'Setting', disabled: true },
]

onMounted(async () => {
  // 已有 Token 时拉取最新用户信息；过期 Token 由 request.js 统一跳转登录页
  if (!userStore.isLoggedIn) return
  try {
    await userStore.fetchMe()
  } catch {
    // 静默，401 由全局拦截器处理
  }
})

async function handleLogout() {
  await userStore.logout()
  ElMessage.success('已退出登录')
  router.push('/login')
}
</script>

<template>
  <el-container class="layout">
    <el-aside width="220px" class="aside">
      <div class="logo">AI Knowledge Hub</div>
      <el-menu :default-active="route.path" router class="menu">
        <el-menu-item v-for="item in menuItems" :key="item.path" :index="item.path" :disabled="item.disabled">
          <el-icon v-if="item.icon"><component :is="item.icon" /></el-icon>
          <span>{{ item.label }}</span>
          <el-tag v-if="item.disabled" size="small" type="info" class="soon">Phase 2+</el-tag>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <span class="page-title">{{ route.meta?.title || '' }}</span>
        <el-dropdown trigger="click">
          <span class="user-info">
            <el-avatar :size="30">{{ (userStore.user?.nickname || userStore.user?.username || 'U').slice(0, 1) }}</el-avatar>
            <span class="username">{{ userStore.user?.nickname || userStore.user?.username }}</span>
            <el-tag size="small" :type="userStore.role === 'ADMIN' ? 'danger' : 'info'">{{ userStore.role }}</el-tag>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="logout" @click="handleLogout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>

      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout {
  min-height: 100vh;
}
.aside {
  background: #1f2d3d;
  color: #fff;
}
.logo {
  height: 60px;
  line-height: 60px;
  text-align: center;
  font-size: 16px;
  font-weight: 600;
  color: #fff;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}
.menu {
  border-right: none;
  background: transparent;
}
.menu :deep(.el-menu-item) {
  color: #c0c4cc;
}
.menu :deep(.el-menu-item.is-active) {
  color: #fff;
  background: rgba(64, 158, 255, 0.15);
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #fff;
  border-bottom: 1px solid #e4e7ed;
}
.page-title {
  font-size: 16px;
  font-weight: 600;
}
.user-info {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  outline: none;
}
.username {
  font-size: 14px;
  color: #303133;
}
.main {
  background: #f5f7fa;
}
.soon {
  margin-left: auto;
}
</style>
