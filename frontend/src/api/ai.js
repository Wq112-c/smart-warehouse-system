import request from '@/utils/request'
import { getToken } from '@/utils/auth'

// 智能问答
export function chatAI(data) {
  return request({
    url: '/ai/chat',
    method: 'post',
    data
  })
}

// SSE 流式问答
export function chatAIStream({
  sessionId,
  message,
  regenerate,
  signal,
  onSession,
  onStep,
  onDelta,
  onDone,
  onError
}) {
  const url = `${process.env.VUE_APP_BASE_API}/ai/chat/stream`
  const fetchOptions = {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      token: getToken()
    },
    body: JSON.stringify({
      sessionId,
      message,
      regenerate: regenerate || false
    })
  }
  if (signal) {
    fetchOptions.signal = signal
  }

  fetch(url, fetchOptions)
    .then(async response => {
      if (!response.ok) {
        throw new Error('请求失败')
      }
      const reader = response.body.getReader()
      const decoder = new TextDecoder('utf-8')
      let buffer = ''

      let reading = true
      while (reading) {
        const { done, value } = await reader.read()
        if (done) {
          reading = false
          break
        }
        buffer += decoder.decode(value, { stream: true })
        const lines = buffer.split('\n')
        buffer = lines.pop()

        for (const line of lines) {
          const trimmed = line.trim()
          if (!trimmed.startsWith('data:')) {
            continue
          }
          const payload = JSON.parse(trimmed.substring(5).trim())
          if (payload.type === 'session' && onSession) {
            onSession(payload.data)
          } else if (payload.type === 'step' && onStep) {
            onStep(payload.data)
          } else if (payload.type === 'delta' && onDelta) {
            onDelta(payload.data)
          } else if (payload.type === 'error' && onError) {
            onError(new Error(payload.data || '生成失败'))
          } else if (payload.type === 'done' && onDone) {
            onDone(payload.data)
          }
        }
      }
    })
    .catch(error => {
      if (onError) {
        onError(error)
      }
    })
}

// 获取对话历史
export function getAiHistory(sessionId) {
  return request({
    url: '/ai/chat/history',
    method: 'get',
    params: {
      sessionId
    }
  })
}

// 停止生成
export function stopChatStream(sessionId) {
  return request({
    url: '/ai/chat/stop',
    method: 'post',
    params: {
      sessionId
    }
  })
}
