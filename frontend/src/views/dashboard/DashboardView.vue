<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getDashboardStats } from '@/api/dashboard'
import { getDashboardAiStats } from '@/api/dashboard'
import { getHealth } from '@/api/health'

const router = useRouter()

const health = ref(null)
const healthLoading = ref(false)
const healthError = ref('')

const stats = ref(null)
const statsLoading = ref(false)
const aiStats = ref(null)
const aiStatsLoading = ref(false)

const techs = [
  { name: 'Spring Boot 3.5', desc: 'Java 21 后端框架，分层架构' },
  { name: 'MyBatis + MySQL 8', desc: '数据建模与业务 CRUD' },
  { name: 'Redis 7', desc: '会话与用户信息缓存' },
  { name: 'Qdrant', desc: '独立向量数据库，支撑 RAG' },
  { name: 'Vue 3 + Vite', desc: 'Element Plus 管理后台前端' },
  { name: 'RAG + Agent', desc: 'Embedding / 检索 / Function Calling / Workflow' },
]

const statusType = (value) => {
  if (value === 'UP' || value === 'CONFIGURED') return 'success'
  if (value === 'NOT_CONFIGURED') return 'info'
  return 'danger'
}

const statusLabel = (status) =>
  ({ READY: '成功', PROCESSING: '处理中', FAILED: '失败', PENDING: '等待处理' }[status] || status)
const statusTagType = (status) =>
  ({ READY: 'success', PROCESSING: 'warning', FAILED: 'danger', PENDING: 'info' }[status] || 'info')

async function loadHealth() {
  healthLoading.value = true
  healthError.value = ''
  try {
    health.value = await getHealth()
  } catch {
    healthError.value = '无法连接后端服务，请确认 Spring Boot 已启动。'
  } finally {
    healthLoading.value = false
  }
}

async function loadStats() {
  statsLoading.value = true
  try {
    stats.value = await getDashboardStats()
    aiStats.value = await getDashboardAiStats()
  } finally {
    statsLoading.value = false
  }
}

function goDocuments(row) {
  router.push(`/knowledge/${row.knowledgeBaseId}/documents`)
}

onMounted(() => {
  loadHealth()
  loadStats()
})
</script>

<template>
  <div class="page">
    <section class="hero">
      <h1>企业级智能知识库与 Agent 问答系统</h1>
      <p>基于 RAG + Function Calling + Agent + Workflow 的完整 AI 应用后端工程</p>
      <el-button :loading="healthLoading" @click="loadHealth">刷新状态</el-button>
    </section>

    <el-alert
      v-if="healthError"
      :title="healthError"
      type="error"
      show-icon
      :closable="false"
    />

    <section class="section">
      <h2>数据概览</h2>
      <el-row v-loading="statsLoading" :gutter="16">
        <el-col :span="6">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value">{{ stats?.knowledgeBaseCount ?? '-' }}</div>
            <div class="stat-label">知识库数量</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value">{{ stats?.documentCount ?? '-' }}</div>
            <div class="stat-label">文档数量</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value">{{ stats?.chunkCount ?? '-' }}</div>
            <div class="stat-label">Chunk 数量</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value">{{ health?.status ?? '-' }}</div>
            <div class="stat-label">后端状态</div>
          </el-card>
        </el-col>
      </el-row>
    </section>

    <section class="section">
      <h2>向量索引统计</h2>
      <el-row v-loading="statsLoading" :gutter="16">
        <el-col :span="8">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value success">{{ stats?.indexedChunks ?? '-' }}</div>
            <div class="stat-label">已索引 Chunk</div>
          </el-card>
        </el-col>
        <el-col :span="8">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value info">{{ stats?.pendingChunks ?? '-' }}</div>
            <div class="stat-label">待索引 Chunk</div>
          </el-card>
        </el-col>
        <el-col :span="8">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value danger">{{ stats?.failedChunks ?? '-' }}</div>
            <div class="stat-label">索引失败 Chunk</div>
          </el-card>
        </el-col>
      </el-row>
      <p class="tip">
        未配置 Embedding API 时无法索引；配置后在文档页点击「建立索引」，失败原因会写入 vector_error。
      </p>
    </section>

    <section class="section">
      <h2>AI 调用统计</h2>
      <el-row v-loading="statsLoading" :gutter="16">
        <el-col :span="4">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value">{{ aiStats?.totalCalls ?? '-' }}</div>
            <div class="stat-label">AI 总调用次数</div>
          </el-card>
        </el-col>
        <el-col :span="4">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value">{{ aiStats?.todayCalls ?? '-' }}</div>
            <div class="stat-label">今日调用</div>
          </el-card>
        </el-col>
        <el-col :span="4">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value">{{ aiStats?.ragCalls ?? '-' }}</div>
            <div class="stat-label">RAG 调用次数</div>
          </el-card>
        </el-col>
        <el-col :span="4">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value">{{ aiStats ? `${(aiStats.successRate * 100).toFixed(1)}%` : '-' }}</div>
            <div class="stat-label">AI 成功率</div>
          </el-card>
        </el-col>
        <el-col :span="4">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value">{{ aiStats ? Math.round(aiStats.avgLatencyMs) : '-' }}</div>
            <div class="stat-label">平均响应 (ms)</div>
          </el-card>
        </el-col>
        <el-col :span="4">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value">{{ aiStats?.totalTokens ?? '-' }}</div>
            <div class="stat-label">Token 使用量</div>
          </el-card>
        </el-col>
      </el-row>
    </section>

    <section class="section">
      <h2>最近上传文档</h2>
      <el-table v-loading="statsLoading" :data="stats?.recentDocuments || []" border stripe size="small">
        <el-table-column prop="originalName" label="文件名" min-width="200" show-overflow-tooltip />
        <el-table-column prop="fileType" label="类型" width="80" align="center" />
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="chunkCount" label="Chunk 数" width="90" align="center" />
        <el-table-column label="上传时间" width="170">
          <template #default="{ row }">{{ new Date(row.createdAt).toLocaleString() }}</template>
        </el-table-column>
        <el-table-column label="操作" width="110">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="goDocuments(row)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>
    </section>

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
  </div>
</template>

<style scoped>
.hero {
  text-align: center;
  padding: 32px 0 24px;
}
.hero h1 {
  margin: 0 0 12px;
  font-size: 26px;
}
.hero p {
  color: #909399;
  margin: 0 0 16px;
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
.stat-card {
  text-align: center;
}
.stat-value {
  font-size: 28px;
  font-weight: 700;
  color: #409eff;
}
.stat-value.success {
  color: #67c23a;
}
.stat-value.info {
  color: #909399;
}
.stat-value.danger {
  color: #f56c6c;
}
.stat-label {
  margin-top: 8px;
  color: #909399;
  font-size: 13px;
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
