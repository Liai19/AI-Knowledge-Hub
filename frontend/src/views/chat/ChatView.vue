<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { marked } from 'marked'
import { getKnowledgeBases } from '@/api/knowledge'
import { getDocumentChunks } from '@/api/document'
import {
  deleteConversation,
  getConversations,
  getMessages,
  sendChat,
} from '@/api/chat'

const conversations = ref([])
const knowledgeBases = ref([])
const currentConversationId = ref(null)
const messages = ref([])
const input = ref('')
const sending = ref(false)
const loadingHistory = ref(false)
const messageListRef = ref()

const form = reactive({
  knowledgeBaseId: null,
  mode: 'rag',
})

const citationDrawerVisible = ref(false)
const citationChunks = ref([])
const citationLoading = ref(false)

const currentModeLabel = computed(() =>
  form.mode === 'rag' ? '知识库问答' : form.mode === 'tool' ? '智能工具' : form.mode === 'agent' ? '智能 Agent' : '普通对话')
const toolCallVisible = reactive({})
const agentStepVisible = reactive({})

function renderMarkdown(content) {
  try {
    return marked.parse(content || '')
  } catch {
    return content || ''
  }
}

function parseCitations(metadata) {
  if (!metadata) return []
  try {
    const parsed = JSON.parse(metadata)
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

function parseToolCalls(metadata) {
  if (!metadata) return []
  try {
    const parsed = JSON.parse(metadata)
    return Array.isArray(parsed?.toolCalls) ? parsed.toolCalls : []
  } catch {
    return []
  }
}

async function loadConversations() {
  conversations.value = await getConversations()
}

async function loadKnowledgeBases() {
  knowledgeBases.value = await getKnowledgeBases()
  if (knowledgeBases.value.length > 0 && !form.knowledgeBaseId) {
    form.knowledgeBaseId = knowledgeBases.value[0].id
  }
}

async function openConversation(conversationId) {
  currentConversationId.value = conversationId
  loadingHistory.value = true
  try {
    const list = await getMessages(conversationId)
    messages.value = list
      .filter((message) => message.role === 'USER' || message.role === 'ASSISTANT')
      .map((message) => ({
        role: message.role === 'USER' ? 'user' : 'assistant',
        content: message.content,
        citations: message.role === 'ASSISTANT' ? parseCitations(message.metadata) : [],
        toolCalls: message.role === 'ASSISTANT' ? parseToolCalls(message.metadata) : [],
        agentSteps: [],
      }))
    scrollToBottom()
  } finally {
    loadingHistory.value = false
  }
}

function newConversation() {
  currentConversationId.value = null
  messages.value = []
}

async function removeConversation(row) {
  try {
    await ElMessageBox.confirm(`确定删除会话「${row.title}」吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  await deleteConversation(row.id)
  ElMessage.success('已删除')
  if (currentConversationId.value === row.id) {
    newConversation()
  }
  await loadConversations()
}

async function send() {
  const content = input.value.trim()
  if (!content) return
  if (form.mode === 'rag' && !form.knowledgeBaseId) {
    ElMessage.warning('请先选择知识库')
    return
  }
  messages.value.push({ role: 'user', content, citations: [] })
  input.value = ''
  sending.value = true
  scrollToBottom()
  try {
    const data = await sendChat({
      conversationId: currentConversationId.value,
      knowledgeBaseId: form.knowledgeBaseId,
      message: content,
      mode: form.mode,
    })
    currentConversationId.value = data.conversationId
    messages.value.push({
      role: 'assistant',
      content: data.message.content,
      citations: data.citations || [],
      toolCalls: data.toolCalls || [],
      agentSteps: data.agentSteps || [],
    })
    await loadConversations()
    scrollToBottom()
  } catch (e) {
    ElMessage.error(e.message || '请求失败')
  } finally {
    sending.value = false
  }
}

async function showCitation(citation) {
  citationDrawerVisible.value = true
  citationLoading.value = true
  citationChunks.value = []
  try {
    citationChunks.value = await getDocumentChunks(citation.documentId)
  } catch (e) {
    ElMessage.error(e.message || '加载 Chunk 失败')
  } finally {
    citationLoading.value = false
  }
}

function scrollToBottom() {
  nextTick(() => {
    if (messageListRef.value) {
      messageListRef.value.scrollTop = messageListRef.value.scrollHeight
    }
  })
}

function formatArguments(argumentsText) {
  try {
    const parsed = JSON.parse(argumentsText)
    return Object.entries(parsed)
      .map(([key, value]) => `${key}=${value}`)
      .join('，')
  } catch {
    return argumentsText
  }
}

onMounted(async () => {
  await Promise.all([loadConversations(), loadKnowledgeBases()])
})
</script>

<template>
  <el-container class="chat-layout">
    <el-aside width="260px" class="conv-aside">
      <div class="conv-header">
        <span>会话列表</span>
        <el-button size="small" type="primary" @click="newConversation">新建会话</el-button>
      </div>
      <el-scrollbar class="conv-list">
        <div
          v-for="conv in conversations"
          :key="conv.id"
          class="conv-item"
          :class="{ active: conv.id === currentConversationId }"
          @click="openConversation(conv.id)"
        >
          <div class="conv-title">{{ conv.title }}</div>
          <div class="conv-meta">
            {{ conv.messageCount }} 条消息 · {{ new Date(conv.updatedAt).toLocaleString() }}
          </div>
          <el-button
            link
            type="danger"
            size="small"
            class="conv-delete"
            @click.stop="removeConversation(conv)"
          >
            删除
          </el-button>
        </div>
        <el-empty v-if="conversations.length === 0" description="暂无会话" :image-size="60" />
      </el-scrollbar>
    </el-aside>

    <el-main class="chat-main">
      <div class="chat-toolbar">
        <el-radio-group v-model="form.mode" size="small">
          <el-radio-button value="rag">知识库问答</el-radio-button>
          <el-radio-button value="plain">普通对话</el-radio-button>
          <el-radio-button value="tool">智能工具</el-radio-button>
          <el-radio-button value="agent">智能 Agent</el-radio-button>
        </el-radio-group>
        <el-select
          v-model="form.knowledgeBaseId"
          size="small"
          style="width: 220px"
          placeholder="选择知识库"
          :disabled="form.mode === 'plain'"
        >
          <el-option v-for="kb in knowledgeBases" :key="kb.id" :label="kb.name" :value="kb.id" />
        </el-select>
        <span class="mode-tip">当前：{{ currentModeLabel }}</span>
      </div>

      <div ref="messageListRef" v-loading="loadingHistory" class="message-list">
        <div v-for="(msg, index) in messages" :key="index" class="message-row" :class="msg.role">
          <div class="bubble">
            <div v-if="msg.role === 'assistant'" class="markdown-body" v-html="renderMarkdown(msg.content)" />
            <div v-else class="user-text">{{ msg.content }}</div>
            <div v-if="msg.role === 'assistant' && msg.toolCalls.length > 0" class="tool-calls">
              <div class="tool-calls-title">调用工具：</div>
              <div
                v-for="(toolCall, ti) in msg.toolCalls"
                :key="ti"
                class="tool-call-item"
                @click="toolCallVisible[`${index}-${ti}`] = !toolCallVisible[`${index}-${ti}`]"
              >
                🔧 {{ toolCall.name }}
                <span v-if="toolCallVisible[`${index}-${ti}`]" class="tool-call-args">
                  参数：{{ formatArguments(toolCall.arguments) }}
                </span>
              </div>
            </div>
            <div v-if="msg.role === 'assistant' && msg.agentSteps.length > 0" class="agent-steps">
              <div class="agent-steps-title">Agent 执行过程</div>
              <div
                v-for="(step, si) in msg.agentSteps"
                :key="si"
                class="agent-step"
                @click="agentStepVisible[`${index}-${si}`] = !agentStepVisible[`${index}-${si}`]"
              >
                Step {{ step.step }} 🔧 {{ step.toolName }}
                <el-tag size="small" :type="step.success ? 'success' : 'danger'">
                  {{ step.success ? '成功' : '失败' }}
                </el-tag>
                <div v-if="agentStepVisible[`${index}-${si}`]" class="agent-step-detail">
                  <div>参数：{{ formatArguments(step.arguments) }}</div>
                  <div class="agent-step-summary">{{ step.summary }}</div>
                </div>
              </div>
            </div>
            <div v-if="msg.role === 'assistant' && msg.citations.length > 0" class="citations">
              <div class="citations-title">引用来源：</div>
              <div
                v-for="(citation, ci) in msg.citations"
                :key="ci"
                class="citation-item"
                @click="showCitation(citation)"
              >
                📄 {{ citation.documentName }}
                <template v-if="citation.pageNumber != null"> · 第 {{ citation.pageNumber }} 页</template>
                · 相关度 {{ citation.score.toFixed(4) }}
              </div>
            </div>
          </div>
        </div>
        <div v-if="sending" class="message-row assistant">
          <div class="bubble typing">AI 思考中…</div>
        </div>
        <el-empty v-if="!sending && messages.length === 0" description="开始新的对话吧" :image-size="80" />
      </div>

      <div class="chat-input">
        <el-input
          v-model="input"
          type="textarea"
          :rows="3"
          resize="none"
          placeholder="输入消息，Enter 发送，Shift+Enter 换行"
          @keydown.enter.exact.prevent="send"
        />
        <el-button type="primary" :loading="sending" @click="send">发送</el-button>
      </div>
    </el-main>

    <el-drawer v-model="citationDrawerVisible" title="引用 Chunk" size="520px">
      <div v-loading="citationLoading">
        <div v-for="chunk in citationChunks" :key="chunk.id" class="chunk-box">
          <div class="chunk-head">
            Chunk #{{ chunk.chunkIndex + 1 }}
            <el-tag v-if="chunk.pageNumber != null" size="small" type="info">第 {{ chunk.pageNumber }} 页</el-tag>
          </div>
          <pre class="chunk-content">{{ chunk.content }}</pre>
        </div>
      </div>
    </el-drawer>
  </el-container>
</template>

<style scoped>
.chat-layout {
  height: calc(100vh - 140px);
  border: 1px solid #e4e7ed;
  border-radius: 8px;
  background: #fff;
  overflow: hidden;
}
.conv-aside {
  border-right: 1px solid #e4e7ed;
  background: #fafafa;
}
.conv-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px;
  font-weight: 600;
  border-bottom: 1px solid #e4e7ed;
}
.conv-list {
  height: calc(100% - 52px);
}
.conv-item {
  position: relative;
  padding: 12px;
  border-bottom: 1px solid #f0f2f5;
  cursor: pointer;
}
.conv-item:hover {
  background: #f5f7fa;
}
.conv-item.active {
  background: #ecf5ff;
}
.conv-title {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
  padding-right: 40px;
}
.conv-meta {
  font-size: 12px;
  color: #909399;
  margin-top: 4px;
}
.conv-delete {
  position: absolute;
  top: 12px;
  right: 8px;
}
.chat-main {
  display: flex;
  flex-direction: column;
  padding: 0;
  height: 100%;
}
.chat-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
  border-bottom: 1px solid #e4e7ed;
}
.mode-tip {
  font-size: 13px;
  color: #909399;
}
.message-list {
  flex: 1;
  overflow-y: auto;
  padding: 16px;
  background: #f5f7fa;
}
.message-row {
  display: flex;
  margin-bottom: 14px;
}
.message-row.user {
  justify-content: flex-end;
}
.bubble {
  max-width: 76%;
  padding: 12px 14px;
  border-radius: 8px;
  background: #fff;
  border: 1px solid #e4e7ed;
  line-height: 1.7;
}
.message-row.user .bubble {
  background: #409eff;
  color: #fff;
  border: none;
}
.user-text {
  white-space: pre-wrap;
  word-break: break-word;
}
.typing {
  color: #909399;
}
.citations {
  margin-top: 10px;
  border-top: 1px dashed #dcdfe6;
  padding-top: 8px;
}
.citations-title {
  font-size: 12px;
  color: #909399;
  margin-bottom: 4px;
}
.tool-calls {
  margin-top: 10px;
  border-top: 1px dashed #dcdfe6;
  padding-top: 8px;
}
.tool-calls-title {
  font-size: 12px;
  color: #909399;
  margin-bottom: 4px;
}
.tool-call-item {
  font-size: 13px;
  color: #e6a23c;
  cursor: pointer;
  margin-bottom: 4px;
}
.tool-call-args {
  display: block;
  color: #606266;
  font-size: 12px;
  margin-top: 2px;
}
.agent-steps {
  margin-top: 10px;
  border-top: 1px dashed #dcdfe6;
  padding-top: 8px;
}
.agent-steps-title {
  font-size: 12px;
  color: #909399;
  margin-bottom: 4px;
}
.agent-step {
  font-size: 13px;
  color: #409eff;
  cursor: pointer;
  margin-bottom: 6px;
  display: flex;
  align-items: center;
  gap: 8px;
}
.agent-step-detail {
  width: 100%;
  color: #606266;
  font-size: 12px;
  background: #f7f8fa;
  border-radius: 4px;
  padding: 6px 8px;
}
.agent-step-summary {
  margin-top: 4px;
  word-break: break-word;
}
.citation-item {
  font-size: 13px;
  color: #409eff;
  cursor: pointer;
  margin-bottom: 4px;
}
.citation-item:hover {
  text-decoration: underline;
}
.chat-input {
  display: flex;
  gap: 12px;
  padding: 12px 16px;
  border-top: 1px solid #e4e7ed;
  align-items: flex-end;
}
.chat-input .el-input {
  flex: 1;
}
.chunk-box {
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  padding: 10px;
  margin-bottom: 10px;
}
.chunk-head {
  font-weight: 600;
  font-size: 13px;
  margin-bottom: 6px;
  display: flex;
  align-items: center;
  gap: 8px;
}
.chunk-content {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: inherit;
  font-size: 13px;
  color: #303133;
}
.markdown-body :deep(h1), .markdown-body :deep(h2), .markdown-body :deep(h3) {
  font-size: 16px;
  margin: 10px 0 6px;
}
.markdown-body :deep(p) {
  margin: 6px 0;
}
.markdown-body :deep(ul), .markdown-body :deep(ol) {
  padding-left: 20px;
}
.markdown-body :deep(pre) {
  background: #282c34;
  color: #abb2bf;
  padding: 10px;
  border-radius: 6px;
  overflow-x: auto;
}
.markdown-body :deep(code) {
  background: #f0f2f5;
  padding: 2px 4px;
  border-radius: 3px;
}
.markdown-body :deep(pre code) {
  background: transparent;
  padding: 0;
}
</style>
