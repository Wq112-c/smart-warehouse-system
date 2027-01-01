import { createOrder } from '@/api/order'
import { getToken } from '@/utils/auth'

const storageKey = 'warehouse.pendingOrder'
let memory = null

function hex(bytes) {
  return Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('')
}

// 只在当前标签页恢复同一登录会话的请求，不把登录令牌写入存储。
// 普通 HTTP 环境没有 SubtleCrypto 时，仍可在当前页面重试。
async function session() {
  const token = getToken() || ''
  if (!window.crypto.subtle) return token
  const bytes = Uint8Array.from(token, c => c.charCodeAt(0))
  return hex(new Uint8Array(await window.crypto.subtle.digest('SHA-256', bytes)))
}

function save(value) {
  memory = value
  if (!window.crypto.subtle) return
  try {
    if (value) window.sessionStorage.setItem(storageKey, JSON.stringify(value))
    else window.sessionStorage.removeItem(storageKey)
  } catch (_) {
    // 禁用浏览器存储时，当前页面仍保留原请求。
  }
}

function read(owner) {
  if (!memory && window.crypto.subtle) {
    try {
      memory = JSON.parse(window.sessionStorage.getItem(storageKey))
    } catch (_) {
      return null
    }
  }
  return memory && memory.owner === owner ? memory.data : null
}

export async function pendingOrder() {
  return read(await session())
}

export function forgetOrder(requestId) {
  if (memory && memory.data.requestId === requestId) save(null)
}

function content(data) {
  const lines = data.goodsList.map(row => [row.goodsId, row.num, row.cartId].join(':')).sort()
  return JSON.stringify([data.supplierId, data.remark, lines])
}

export async function submitOrder(data, confirm) {
  const owner = await session()
  const previous = read(owner)
  // 重试按钮只能重放当前未确认请求，不能重新发送过期的页面快照。
  if (data.requestId && (!previous || data.requestId !== previous.requestId)) return null
  let intent = previous
  if (!previous || content(previous) !== content(data)) {
    if (previous) {
      await confirm('上次下单结果尚未确认。继续会按本次选择另建订单，请先核实上次订单。', '确认新购买', {
        confirmButtonText: '另建订单', cancelButtonText: '取消', type: 'warning'
      })
    }
    intent = { ...data, requestId: hex(window.crypto.getRandomValues(new Uint8Array(16))) }
    save({ owner, data: intent })
  }
  const result = await createOrder(intent)
  if (!result || !result.data) throw new Error('未收到订单编号')
  forgetOrder(intent.requestId)
  return result
}
