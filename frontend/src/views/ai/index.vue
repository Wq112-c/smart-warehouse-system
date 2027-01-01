<template>
  <div class="app-container chat">
    <header class="page-heading">
      <div>
        <h1>智能助手</h1>
        <p>仓储业务问答 · DeepSeek</p>
      </div>
      <el-button icon="el-icon-plus" :disabled="loading" @click="newChat">新对话</el-button>
    </header>
    <section class="data-panel chat-panel">
      <div v-if="!messages.length" class="suggestions">
        <i class="el-icon-magic-stick" />
        <h2>今天想了解什么？</h2>
        <div class="questions">
          <button v-for="prompt in suggestions" :key="prompt.text" type="button" @click="choose(prompt.text)">
            <i :class="prompt.icon" />{{ prompt.text }}
          </button>
        </div>
      </div>
      <div v-else ref="messageList" class="message-list" role="log">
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
            <div class="message-bubble">{{ item.content || (loading ? '正在思考…' : '') }}</div>
            <div v-if="item.role === 'assistant' && index === messages.length - 1" class="message-actions">
              <el-button size="mini" type="text" :disabled="loading" @click="regenerate(item)">重新生成</el-button>
            </div>
          </div>
        </div>
      </div>
      <div class="composer">
        <el-input
          ref="question"
          v-model="input"
          type="textarea"
          resize="none"
          :autosize="{ minRows: 2, maxRows: 5 }"
          placeholder="输入想了解的仓储问题"
          @keydown.enter.exact.native="onEnter"
        />
        <div class="send-bar">
          <span>Enter 发送，Shift + Enter 换行</span>
          <el-button v-if="loading" size="small" type="danger" plain @click="stopGeneration">停止生成</el-button>
          <el-button v-else size="small" type="primary" icon="el-icon-position" :disabled="!input.trim()" @click="send">发送</el-button>
        </div>
      </div>
    </section>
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
    suggestions() {
      const can = this.$store.getters.can
      const prompts = [
        { key: 'userorder:query', text: can('order:listAll') ? '今天新增了多少订单？' : '我的订单分别是什么状态？', icon: 'el-icon-document' },
        { key: 'stock:query', text: '哪些物料低于安全库存？', icon: 'el-icon-box' },
        { key: 'logistics:query', text: '查询防滑手套的规格和单价', icon: 'el-icon-collection' },
        { key: 'supplier:query', text: '有哪些可选的供应商？', icon: 'el-icon-truck' },
        { key: 'purchase:stat', text: '汇总采购单数量和金额', icon: 'el-icon-pie-chart' }
      ]
      return prompts.filter(item => can(item.key))
    },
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
    choose(text) {
      this.input = text
      this.$refs.question.focus()
    },
    onEnter(event) {
      if (event.isComposing || event.keyCode === 229) return
      event.preventDefault()
      this.send()
    },
    async initSession() {
      const id = localStorage.getItem('ai_session_id')
      if (!id) return
      this.sessionId = id
      const res = await getAiHistory(id)
      if (this.sessionId === id && !this.messages.length) {
        this.messages = res.data || []
      }
    },
    newChat() {
      this.sessionId = ''
      this.input = ''
      this.messages = []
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
      const content = this.input.trim()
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

<style scoped lang="scss">
@import '~@/styles/variables';

.chat { display: flex; flex-direction: column; height: calc(100vh - 120px); height: calc(100dvh - 120px); min-height: 510px; }
.chat-panel { flex: 1; min-height: 0; display: flex; flex-direction: column; padding: 22px; }
.suggestions, .message-list { flex: 1; overflow-y: auto; min-height: 0; padding: 12px 0 24px; }
.suggestions {
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  > i { margin-top: auto; background: #e1f6f0; color: $brand; font-size: 32px; padding: 16px; border-radius: 20px; }
  h2 { font-size: 23px; margin: 18px 0 24px; }
}
.questions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  justify-content: center;
  max-width: 770px;
  margin-bottom: auto;
  button {
    display: flex; gap: 9px; align-items: center; padding: 13px 16px; cursor: pointer;
    background: #fff; border: 1px solid $line; border-radius: 10px; color: #405963;
    &:hover { color: $brand; border-color: #8dcac0; background: #f6fcfa; }
    i { font-size: 18px; color: $brand; }
  }
}
.message-row, .composer { width: 100%; max-width: 930px; margin: 0 auto; }
.message-row { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 22px; }
.message-avatar { flex: none; width: 34px; line-height: 34px; border-radius: 11px; text-align: center; font-weight: 600; background: #dcf4ee; color: $brand; }
.message-content { max-width: min(82%, 760px); }
.message-bubble { white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.8; background: $canvas; padding: 12px 16px; border-radius: 4px 14px 14px; }
.user {
  flex-direction: row-reverse;
  .message-avatar { color: white; background: #174e51; }
  .message-bubble { color: white; background: $brand; border-radius: 14px 4px 14px 14px; }
}
.tool-step { color: $brand; font-size: 13px; padding-bottom: 6px; }
.composer {
  border: 1px solid #cfddde; border-radius: 15px; padding: 10px 14px 12px; box-shadow: 0 4px 20px #0e4f470a;
  &:focus-within { border-color: $brand; }
  ::v-deep .el-textarea__inner { padding: 5px; border: none; box-shadow: none; line-height: 1.6; font-size: 15px; }
}
.send-bar { display: flex; align-items: center; justify-content: space-between; padding-left: 6px; color: $muted; font-size: 12px; }
@media (max-width: 700px) {
  .chat { height: calc(100vh - 96px); height: calc(100dvh - 96px); }
  .chat-panel { padding: 12px; }
  .suggestions > i { font-size: 24px; padding: 12px; }
  .suggestions h2 { margin: 12px 0; font-size: 20px; }
  .questions { gap: 7px; }
  .questions button { padding: 9px 12px; font-size: 13px; }
  .send-bar { justify-content: flex-end; }
  .send-bar span { display: none; }
}
</style>
