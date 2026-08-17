<script setup>
import { onMounted, ref } from 'vue'
import { getAiLogs } from '@/api/admin'

const logs = ref([])
const loading = ref(false)

const typeLabel = (type) =>
  ({ RAG_CHAT: '知识库问答', CHAT: '普通对话', TOOL_CHAT: '智能工具' }[type] || type)

async function load() {
  loading.value = true
  try {
    logs.value = await getAiLogs(100)
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="toolbar">
      <h2>AI 调用日志</h2>
      <el-button :loading="loading" @click="load">刷新</el-button>
    </div>
    <el-table v-loading="loading" :data="logs" border stripe size="small">
      <el-table-column label="时间" width="170">
        <template #default="{ row }">{{ new Date(row.createdAt).toLocaleString() }}</template>
      </el-table-column>
      <el-table-column prop="username" label="用户" width="120" />
      <el-table-column prop="model" label="模型" min-width="140" />
      <el-table-column label="类型" width="110" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="row.requestType === 'RAG_CHAT' ? 'primary' : 'info'">
            {{ typeLabel(row.requestType) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="toolCount" label="工具数" width="80" align="center" />
      <el-table-column prop="workflowIntent" label="意图" width="80" align="center" />
      <el-table-column prop="agentSteps" label="步数" width="70" align="center" />
      <el-table-column prop="promptTokens" label="输入 Token" width="90" align="right" />
      <el-table-column prop="completionTokens" label="输出 Token" width="90" align="right" />
      <el-table-column prop="totalTokens" label="总 Token" width="90" align="right" />
      <el-table-column prop="latencyMs" label="耗时(ms)" width="90" align="right" />
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tooltip v-if="row.success !== 1 && row.errorMessage" :content="`${row.errorCode || ''} ${row.errorMessage}`" placement="top">
            <el-tag size="small" :type="row.success === 1 ? 'success' : 'danger'">
              {{ row.success === 1 ? '成功' : '失败' }}
            </el-tag>
          </el-tooltip>
          <el-tag v-else size="small" :type="row.success === 1 ? 'success' : 'danger'">
            {{ row.success === 1 ? '成功' : '失败' }}
          </el-tag>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}
.toolbar h2 {
  margin: 0;
}
</style>
