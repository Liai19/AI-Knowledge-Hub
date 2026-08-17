<script setup>
import { onMounted, ref } from 'vue'
import { getHealth } from '@/api/health'

const health = ref(null)
const loading = ref(false)
const errorMessage = ref('')

const statusType = (value) => {
  if (value === 'UP' || value === 'CONFIGURED') return 'success'
  if (value === 'NOT_CONFIGURED') return 'info'
  return 'danger'
}

async function loadHealth() {
  loading.value = true
  errorMessage.value = ''
  try {
    health.value = await getHealth()
  } catch (e) {
    errorMessage.value = '无法连接后端服务，请确认 Spring Boot 已启动（端口 8080）。'
  } finally {
    loading.value = false
  }
}

onMounted(loadHealth)
</script>

<template>
  <el-container class="page">
    <el-header class="header">
      <div class="brand">
        <el-icon :size="24"><Collection /></el-icon>
        <span>AI Knowledge Hub</span>
      </div>
      <el-button :loading="loading" @click="loadHealth">刷新状态</el-button>
    </el-header>

    <el-main>
      <section class="hero">
        <h1>企业级智能知识库与 Agent 问答系统</h1>
        <p>基于 RAG + Function Calling + Agent + Workflow 的完整 AI 应用后端工程</p>
      </section>

      <el-alert
        v-if="errorMessage"
        :title="errorMessage"
        type="error"
        show-icon
        :closable="false"
      />

      <section v-if="health" class="section">
        <h2>后端健康状态</h2>
        <el-descriptions :column="5" border>
          <el-descriptions-item label="应用状态">
            <el-tag :type="statusType(health.status)">{{ health.status }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="MySQL">
            <el-tag :type="statusType(health.database)">{{ health.database }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="Redis">
            <el-tag :type="statusType(health.redis)">{{ health.redis }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="Qdrant">
            <el-tag :type="statusType(health.vectorStore)">{{ health.vectorStore }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="AI 服务">
            <el-tag :type="statusType(health.ai)">{{ health.ai }}</el-tag>
          </el-descriptions-item>
        </el-descriptions>
        <p class="tip">
          Phase 0 阶段：MySQL / Redis / Qdrant 未启动或未配置时后端仍可运行，
          对应状态会如实显示 DOWN；AI 未配置时显示 NOT_CONFIGURED。
        </p>
      </section>

      <section class="section">
        <h2>技术栈</h2>
        <div class="tech-grid">
          <el-card v-for="item in techs" :key="item.name" shadow="hover" class="tech-card">
            <template #header>{{ item.name }}</template>
            <p>{{ item.desc }}</p>
          </el-card>
        </div>
      </section>
    </el-main>
  </el-container>
</template>

<script>
const techs = [
  { name: 'Spring Boot 3.5', desc: 'Java 21 后端框架，分层架构' },
  { name: 'MyBatis + MySQL 8', desc: '数据建模与业务 CRUD' },
  { name: 'Redis 7', desc: '会话与用户信息缓存' },
  { name: 'Qdrant', desc: '独立向量数据库，支撑 RAG' },
  { name: 'Vue 3 + Vite', desc: 'Element Plus 管理后台前端' },
  { name: 'RAG + Agent', desc: 'Embedding / 检索 / Function Calling / Workflow' },
]
export default { data: () => ({ techs }) }
</script>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f7fa;
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #fff;
  border-bottom: 1px solid #e4e7ed;
}
.brand {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: 600;
}
.hero {
  text-align: center;
  padding: 48px 0 32px;
}
.hero h1 {
  margin: 0 0 12px;
  font-size: 28px;
}
.hero p {
  color: #909399;
  margin: 0;
}
.section {
  background: #fff;
  border-radius: 8px;
  padding: 24px;
  margin-bottom: 24px;
}
.section h2 {
  margin: 0 0 16px;
  font-size: 18px;
}
.tip {
  color: #909399;
  font-size: 13px;
  margin-top: 12px;
}
.tech-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 16px;
}
.tech-card p {
  color: #606266;
  margin: 0;
  font-size: 14px;
}
</style>
