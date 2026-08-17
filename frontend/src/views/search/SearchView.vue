<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getKnowledgeBases } from '@/api/knowledge'
import { searchChunks } from '@/api/vector'

const knowledgeBases = ref([])
const loading = ref(false)
const searching = ref(false)
const results = ref([])
const searchedQuery = ref('')

const form = reactive({
  knowledgeBaseId: null,
  query: '',
  topK: 5,
  scoreThreshold: 0.6,
})

async function loadKnowledgeBases() {
  loading.value = true
  try {
    knowledgeBases.value = await getKnowledgeBases()
    if (knowledgeBases.value.length > 0 && !form.knowledgeBaseId) {
      form.knowledgeBaseId = knowledgeBases.value[0].id
    }
  } finally {
    loading.value = false
  }
}

async function doSearch() {
  if (!form.query.trim()) {
    ElMessage.warning('请输入查询内容')
    return
  }
  if (!form.knowledgeBaseId) {
    ElMessage.warning('请先选择知识库')
    return
  }
  searching.value = true
  try {
    const data = await searchChunks({
      knowledgeBaseId: form.knowledgeBaseId,
      query: form.query.trim(),
      topK: form.topK,
      scoreThreshold: form.scoreThreshold,
    })
    results.value = data.results
    searchedQuery.value = data.query
  } catch (e) {
    results.value = []
    ElMessage.error(e.message || '搜索失败')
  } finally {
    searching.value = false
  }
}

onMounted(loadKnowledgeBases)
</script>

<template>
  <div class="page">
    <section class="section">
      <h2>向量检索测试</h2>
      <p class="tip">
        输入自然语言问题 → Query Embedding → Qdrant 相似度检索 → 返回相关 Chunk。
        该页面用于验证 Phase 3 检索质量，Phase 4 的 RAG 将复用这套检索结果。
      </p>
      <el-form v-loading="loading" inline class="search-form">
        <el-form-item label="知识库">
          <el-select v-model="form.knowledgeBaseId" style="width: 220px" placeholder="选择知识库">
            <el-option v-for="kb in knowledgeBases" :key="kb.id" :label="kb.name" :value="kb.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="Top K">
          <el-input-number v-model="form.topK" :min="1" :max="20" />
        </el-form-item>
        <el-form-item label="Score 阈值">
          <el-input-number v-model="form.scoreThreshold" :min="0" :max="1" :step="0.05" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="searching" @click="doSearch">搜 索</el-button>
        </el-form-item>
      </el-form>
      <el-input
        v-model="form.query"
        size="large"
        placeholder="输入自然语言问题，例如：公司的年假怎么计算？"
        @keyup.enter="doSearch"
      />
    </section>

    <section class="section">
      <h2 v-if="searchedQuery">检索结果：{{ searchedQuery }}</h2>
      <el-alert
        v-else
        title="输入问题后点击搜索。"
        type="info"
        :closable="false"
      />
      <div v-loading="searching" class="result-list">
        <div v-for="(item, index) in results" :key="item.chunkId" class="result-item">
          <div class="result-head">
            <el-tag type="primary">#{{ index + 1 }}</el-tag>
            <span class="doc-name">{{ item.documentName || `文档 ${item.documentId}` }}</span>
            <el-tag v-if="item.pageNumber != null" size="small" type="info">第 {{ item.pageNumber }} 页</el-tag>
            <el-tag size="small" type="warning">Score {{ item.score.toFixed(4) }}</el-tag>
          </div>
          <pre class="result-content">{{ item.content }}</pre>
        </div>
        <el-empty v-if="!searching && results.length === 0" description="暂无结果" />
      </div>
    </section>
  </div>
</template>

<style scoped>
.section {
  background: #fff;
  border-radius: 8px;
  padding: 24px;
  margin-bottom: 24px;
}
.section h2 {
  margin: 0 0 12px;
  font-size: 18px;
}
.tip {
  color: #909399;
  font-size: 13px;
  margin: 0 0 16px;
}
.search-form {
  margin-bottom: 4px;
}
.result-item {
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  padding: 12px;
  margin-top: 12px;
  background: #fafafa;
}
.result-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.doc-name {
  font-weight: 600;
  color: #303133;
}
.result-content {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: inherit;
  font-size: 13px;
  line-height: 1.7;
  color: #303133;
}
</style>
