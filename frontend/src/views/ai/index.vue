<template>
  <div class="ai-chat-container">
    <div class="ai-chat-panel">
      <div class="ai-chat-header">
        <div class="ai-header-icon">
          <i class="el-icon-chat-dot-round" />
        </div>
        <div>
          <h2>智能助手</h2>
          <p>我是基于 DeepSeek 的仓库问答助手</p>
        </div>
        <div class="ai-header-actions">
          <el-button type="text" icon="el-icon-refresh-left" @click="newChat">新对话</el-button>
        </div>
      </div>

      <div ref="messageList" class="message-list">
        <div
          v-for="(item, index) in messages"
          :key="index"
          :class="['message-row', item.role]"
        >
          <div class="message-avatar">{{ item.role === 'user' ? userText : 'AI' }}</div>
          <div class="message-content">
            <div
              v-if="item.role === 'assistant' && item.steps && item.steps.length"
              class="tool-steps"
            >
              <div
                v-for="(step, stepIndex) in item.steps"
                :key="stepIndex"
                class="tool-step"
              >
                <i class="el-icon-cpu" /> {{ step.description }}
              </div>
            </div>
            <div class="message-bubble">{{ item.content }}</div>
            <div v-if="item.role === 'assistant' && index === messages.length - 1" class="message-actions">
              <el-button size="mini" type="text" :disabled="loading" @click="regenerate(item)">重新生成</el-button>
            </div>
          </div>
        </div>
      </div>

      <div class="chat-input-area">
        <el-input
          v-model.trim="input"
          placeholder="输入你的问题，按 Enter 发送"
          @keyup.enter.native="send"
        />
        <el-button v-if="loading" type="danger" plain @click="stopGeneration">停止生成</el-button>
        <el-button v-else type="primary" @click="send">发送</el-button>
      </div>
    </div>
  </div>
</template>

<script>
import { chatAIStream, getAiHistory, stopChatStream } from '@/api/ai'

export default {
  name: 'AI',
  data() {
    return {
      input: '',
      loading: false,
      sessionId: '',
      messages: [],
      abortController: null,
      currentAssistantIndex: -1
    }
  },
  computed: {
    userName() {
      return this.$store.getters.name || '我'
    },
    userText() {
      return this.userName.charAt(0)
    }
  },
  watch: {
    messages: {
      handler() {
        this.scrollToBottom()
      },
      deep: true
    },
    loading() {
      this.scrollToBottom()
    }
  },
  created() {
    this.initSession()
  },
  methods: {
    initSession() {
      this.sessionId = localStorage.getItem('ai_session_id') || ''
      if (this.sessionId) {
        this.loadHistory()
      } else {
        this.messages = [
          {
            role: 'assistant',
            content: '你好，我是智能助手，有什么问题可以问我。'
          }
        ]
      }
    },
    async loadHistory() {
      const res = await getAiHistory(this.sessionId)
      if (res && res.data && res.data.length) {
        this.messages = res.data
      } else {
        this.messages = [
          {
            role: 'assistant',
            content: '你好，我是智能助手，有什么问题可以问我。'
          }
        ]
      }
    },
    newChat() {
      this.sessionId = ''
      this.input = ''
      this.messages = [
        {
          role: 'assistant',
          content: '你好，我是智能助手，有什么问题可以问我。'
        }
      ]
      localStorage.removeItem('ai_session_id')
    },
    scrollToBottom() {
      this.$nextTick(() => {
        if (this.$refs.messageList) {
          this.$refs.messageList.scrollTop = this.$refs.messageList.scrollHeight
        }
      })
    },
    send() {
      const content = this.input
      if (!content || this.loading) {
        return
      }

      this.messages.push({
        role: 'user',
        content
      })
      this.messages.push({
        role: 'assistant',
        content: '',
        steps: []
      })
      this.currentAssistantIndex = this.messages.length - 1
      this.input = ''
      this.loading = true

      const controller = new AbortController()
      this.abortController = controller

      chatAIStream({
        sessionId: this.sessionId,
        message: content,
        signal: controller.signal,
        onSession: sid => {
          this.sessionId = sid
          localStorage.setItem('ai_session_id', sid)
        },
        onStep: step => {
          const item = this.messages[this.currentAssistantIndex]
          if (item && item.steps) {
            item.steps.push(step)
          }
        },
        onDelta: text => {
          const item = this.messages[this.currentAssistantIndex]
          if (item) {
            item.content += text
          }
        },
        onDone: data => {
          const item = this.messages[this.currentAssistantIndex]
          if (item) {
            if (data && data.reply) {
              item.content = data.reply
            }
            if (data && data.steps) {
              item.steps = data.steps
            }
          }
          if (data && data.sessionId) {
            this.sessionId = data.sessionId
            localStorage.setItem('ai_session_id', this.sessionId)
          }
          this.loading = false
          this.abortController = null
        },
        onError: error => {
          const item = this.messages[this.currentAssistantIndex]
          if (item) {
            if (error && error.name === 'AbortError') {
              item.content += '（已停止生成）'
            } else {
              item.content = '请求失败，请稍后重试'
            }
          }
          this.loading = false
          this.abortController = null
        }
      })
    },
    regenerate(item) {
      if (this.loading) {
        return
      }
      const index = this.messages.indexOf(item)
      if (index <= 0) {
        return
      }
      let question = ''
      for (let i = index - 1; i >= 0; i--) {
        if (this.messages[i].role === 'user') {
          question = this.messages[i].content
          break
        }
      }
      if (!question) {
        return
      }
      this.messages.splice(index)
      this.messages.push({
        role: 'assistant',
        content: '',
        steps: []
      })
      this.currentAssistantIndex = this.messages.length - 1
      this.startStream(question, true)
    },
    startStream(content, regenerate) {
      this.loading = true

      const controller = new AbortController()
      this.abortController = controller

      chatAIStream({
        sessionId: this.sessionId,
        message: content,
        regenerate: regenerate || false,
        signal: controller.signal,
        onSession: sid => {
          this.sessionId = sid
          localStorage.setItem('ai_session_id', sid)
        },
        onStep: step => {
          const item = this.messages[this.currentAssistantIndex]
          if (item && item.steps) {
            item.steps.push(step)
          }
        },
        onDelta: text => {
          const item = this.messages[this.currentAssistantIndex]
          if (item) {
            item.content += text
          }
        },
        onDone: data => {
          const item = this.messages[this.currentAssistantIndex]
          if (item) {
            if (data && data.reply) {
              item.content = data.reply
            }
            if (data && data.steps) {
              item.steps = data.steps
            }
          }
          if (data && data.sessionId) {
            this.sessionId = data.sessionId
            localStorage.setItem('ai_session_id', this.sessionId)
          }
          this.loading = false
          this.abortController = null
        },
        onError: error => {
          const item = this.messages[this.currentAssistantIndex]
          if (item) {
            if (error && error.name === 'AbortError') {
              item.content += '（已停止生成）'
            } else {
              item.content = '请求失败，请稍后重试'
            }
          }
          this.loading = false
          this.abortController = null
        }
      })
    },
    stopGeneration() {
      if (this.abortController) {
        if (this.sessionId) {
          stopChatStream(this.sessionId).catch(() => {})
        }
        this.abortController.abort()
      }
    }
  }
}
</script>

<style scoped>
.ai-chat-container {
  height: calc(100vh - 110px);
  min-height: 480px;
  padding: 20px;
}

.ai-chat-panel {
  height: 100%;
  display: flex;
  flex-direction: column;
  background: #fff;
  border: 1px solid #eef1f6;
  border-radius: 8px;
  overflow: hidden;
}

.ai-chat-header {
  display: flex;
  align-items: center;
  padding: 18px 20px;
  border-bottom: 1px solid #eef1f6;
  background: #fafbfc;
}

.ai-header-icon {
  width: 40px;
  height: 40px;
  border-radius: 8px;
  background: #2f54eb;
  color: #fff;
  font-size: 20px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 12px;
}

.ai-chat-header h2 {
  margin: 0 0 4px;
  font-size: 18px;
  color: #1f2d3d;
}

.ai-chat-header p {
  margin: 0;
  font-size: 13px;
  color: #8a94a6;
}

.ai-header-actions {
  margin-left: auto;
}

.message-list {
  flex: 1;
  overflow-y: auto;
  padding: 20px;
  background: #fff;
}

.message-row {
  display: flex;
  align-items: flex-start;
  margin-bottom: 16px;
}

.message-row.user {
  justify-content: flex-end;
}

.message-avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: #d9e4ff;
  color: #2f54eb;
  font-size: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.message-row.user .message-avatar {
  order: 2;
  margin-left: 10px;
  background: #2f54eb;
  color: #fff;
}

.message-row.assistant .message-avatar {
  margin-right: 10px;
}

.message-content {
  max-width: 70%;
  min-width: 0;
}

.message-row.user .message-content {
  display: flex;
  justify-content: flex-end;
}

.message-content .message-bubble {
  max-width: 100%;
}

.message-actions {
  display: flex;
  justify-content: flex-start;
  margin-top: 6px;
}

.message-bubble {
  padding: 10px 14px;
  border-radius: 8px;
  background: #f3f5f9;
  color: #1f2d3d;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

.tool-steps {
  display: flex;
  flex-wrap: wrap;
  margin-bottom: 6px;
}

.tool-step {
  display: inline-flex;
  align-items: center;
  background: #eef3ff;
  color: #2f54eb;
  border-radius: 4px;
  padding: 3px 8px;
  font-size: 12px;
  margin: 0 6px 6px 0;
}

.tool-step i {
  margin-right: 4px;
}

.message-row.user .message-bubble {
  background: #2f54eb;
  color: #fff;
}

.chat-input-area {
  display: flex;
  align-items: center;
  padding: 16px 20px;
  border-top: 1px solid #eef1f6;
  background: #fafbfc;
}

.chat-input-area .el-input {
  margin-right: 10px;
}

.chat-input-area .el-button {
  width: 90px;
}
</style>
