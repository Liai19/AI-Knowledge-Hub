<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteDocument, getDocumentChunks, getDocuments, uploadDocument } from '@/api/document'
import { getKnowledgeBase } from '@/api/knowledge'
import { indexDocument, reindexDocument } from '@/api/vector'

const route = useRoute()
const router = useRouter()
const knowledgeBaseId = computed(() => Number(route.params.id))

const knowledgeBase = ref(null)
const loading = ref(false)
const list = ref([])
const uploading = ref(false)
const fileInput = ref()

const drawerVisible = ref(false)
const chunkLoading = ref(false)
const currentDocument = ref(null)
const chunks = ref([])

const statusType = (status) =>
  ({ READY: 'success', PROCESSING: 'warning', FAILED: 'danger', PENDING: 'info' }[status] || 'info')
const statusLabel = (status) =>
  ({ READY: '成功', PROCESSING: '处理中', FAILED: '失败', PENDING: '等待处理' }[status] || status)

function formatSize(bytes) {
  if (!bytes && bytes !== 0) return '-'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

async function load() {
  loading.value = true
  try {
    knowledgeBase.value = await getKnowledgeBase(knowledgeBaseId.value)
    list.value = await getDocuments(knowledgeBaseId.value)
  } finally {
    loading.value = false
  }
}

function pickFile() {
  fileInput.value.click()
}

async function onFileChange(event) {
  const file = event.target.files[0]
  event.target.value = ''
  if (!file) return
  uploading.value = true
  try {
    const doc = await uploadDocument(knowledgeBaseId.value, file)
    if (doc.status === 'FAILED') {
      ElMessage.warning(`处理失败：${doc.errorMessage || '未知错误'}`)
    } else {
      ElMessage.success(`上传并处理成功（${doc.chunkCount} 个 Chunk）`)
    }
    await load()
  } catch (e) {
    ElMessage.error(e.message || '上传失败')
  } finally {
    uploading.value = false
  }
}

async function showChunks(row) {
  currentDocument.value = row
  drawerVisible.value = true
  chunkLoading.value = true
  try {
    chunks.value = await getDocumentChunks(row.id)
  } catch (e) {
    ElMessage.error(e.message || '加载 Chunk 失败')
  } finally {
    chunkLoading.value = false
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `确定删除文档「${row.originalName}」吗？其 Chunk 将同步删除。`,
      '删除确认',
      { type: 'warning' },
    )
  } catch {
    return
  }
  try {
    await deleteDocument(row.id)
    ElMessage.success('已删除')
    await load()
  } catch (e) {
    ElMessage.error(e.message || '删除失败')
  }
}

async function runIndex(row, isReindex) {
  if (isReindex) {
    try {
      await ElMessageBox.confirm(
        `重新索引将删除「${row.originalName}」的旧向量后重新生成，确定继续吗？`,
        '重新索引确认',
        { type: 'warning' },
      )
    } catch {
      return
    }
  }
  try {
    const result = isReindex ? await reindexDocument(row.id) : await indexDocument(row.id)
    if (result.failed > 0) {
      ElMessage.warning(
        `索引完成：成功 ${result.indexed}，跳过 ${result.skipped}，失败 ${result.failed}`,
      )
    } else {
      ElMessage.success(`索引完成：成功 ${result.indexed}，跳过 ${result.skipped}`)
    }
    await load()
  } catch (e) {
    ElMessage.error(e.message || '索引失败')
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="toolbar">
      <div>
        <el-button link @click="router.push('/knowledge')">← 返回知识库</el-button>
        <h2>{{ knowledgeBase?.name || '文档管理' }}</h2>
      </div>
      <div>
        <span class="hint">支持 PDF / TXT / Markdown，单文件最大 20MB</span>
        <el-button type="primary" :loading="uploading" @click="pickFile">上传文档</el-button>
        <input ref="fileInput" type="file" accept=".txt,.md,.markdown,.pdf" hidden @change="onFileChange" />
      </div>
    </div>

    <el-table v-loading="loading" :data="list" border stripe>
      <el-table-column prop="originalName" label="文件名" min-width="200" show-overflow-tooltip />
      <el-table-column prop="fileType" label="类型" width="80" align="center" />
      <el-table-column label="大小" width="110" align="right">
        <template #default="{ row }">{{ formatSize(row.fileSize) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="130" align="center">
        <template #default="{ row }">
          <el-tooltip v-if="row.status === 'FAILED' && row.errorMessage" :content="row.errorMessage" placement="top">
            <el-tag :type="statusType(row.status)">{{ statusLabel(row.status) }}</el-tag>
          </el-tooltip>
          <el-tag v-else :type="statusType(row.status)">{{ statusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="chunkCount" label="Chunk 数" width="90" align="center" />
      <el-table-column label="向量索引" width="130" align="center">
        <template #default="{ row }">
          <template v-if="row.vectorStats && row.vectorStats.total > 0">
            <el-tooltip :content="`已索引 ${row.vectorStats.indexed} / ${row.vectorStats.total}，失败 ${row.vectorStats.failed}`" placement="top">
              <el-tag
                :type="row.vectorStats.indexed === row.vectorStats.total ? 'success'
                  : (row.vectorStats.failed > 0 ? 'danger' : 'info')"
                size="small"
              >
                {{ row.vectorStats.indexed }}/{{ row.vectorStats.total }}
              </el-tag>
            </el-tooltip>
          </template>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="上传时间" width="170">
        <template #default="{ row }">{{ new Date(row.createdAt).toLocaleString() }}</template>
      </el-table-column>
      <el-table-column label="操作" width="300" fixed="right">
        <template #default="{ row }">
          <el-button size="small" type="primary" :disabled="row.status !== 'READY'" @click="showChunks(row)">
            查看 Chunk
          </el-button>
          <el-button
            size="small"
            type="warning"
            :disabled="row.status !== 'READY' || (row.vectorStats && row.vectorStats.indexed === row.vectorStats.total)"
            @click="runIndex(row, false)"
          >
            建立索引
          </el-button>
          <el-button
            size="small"
            :disabled="row.status !== 'READY' || !(row.vectorStats && row.vectorStats.total > 0)"
            @click="runIndex(row, true)"
          >
            重新索引
          </el-button>
          <el-button size="small" type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-drawer v-model="drawerVisible" :title="`Chunk 列表 - ${currentDocument?.originalName || ''}`" size="560px">
      <div v-loading="chunkLoading" class="chunk-list">
        <div v-for="chunk in chunks" :key="chunk.id" class="chunk-item">
          <div class="chunk-head">
            <span class="chunk-index">Chunk #{{ chunk.chunkIndex + 1 }}</span>
            <el-tag v-if="chunk.pageNumber != null" size="small" type="info">第 {{ chunk.pageNumber }} 页</el-tag>
          </div>
          <pre class="chunk-content">{{ chunk.content }}</pre>
        </div>
        <el-empty v-if="!chunkLoading && chunks.length === 0" description="暂无 Chunk" />
      </div>
    </el-drawer>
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
  margin: 4px 0 0;
}
.hint {
  color: #909399;
  font-size: 13px;
  margin-right: 12px;
}
.chunk-item {
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  padding: 12px;
  margin-bottom: 12px;
  background: #fff;
}
.chunk-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.chunk-index {
  font-weight: 600;
  font-size: 14px;
}
.chunk-content {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: inherit;
  font-size: 13px;
  line-height: 1.7;
  color: #303133;
}
</style>
