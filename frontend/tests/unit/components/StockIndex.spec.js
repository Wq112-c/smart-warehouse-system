import Vue from 'vue'
import ElementUI from 'element-ui'
import StockIndex from '@/views/stock/index.vue'
import request from '@/utils/request'

jest.mock('@/utils/request', () => jest.fn())

const Page = Vue.extend(StockIndex)
const movements = () => request.mock.calls.map(([config]) => config).filter(row => row.method === 'post')

describe('手工出入库', () => {
  let vm
  const pages = []
  beforeAll(() => {
    Vue.use(ElementUI)
    Object.defineProperty(window, 'crypto', { configurable: true, value: require('crypto').webcrypto })
  })

  async function page(token = 'test-session') {
    const instance = new Page({
      beforeCreate() {
        this.$store = { getters: { token, can: () => true }}
      }
    }).$mount()
    pages.push(instance)
    while (instance.restoring) await new Promise(resolve => setTimeout(resolve, 0))
    return instance
  }

  beforeEach(async() => {
    window.sessionStorage.clear()
    request.mockReset()
    request.mockResolvedValue({ code: 1, data: { records: [], total: 0 }})
    vm = await page()
  })

  afterEach(() => {
    pages.splice(0).forEach(instance => instance.$destroy())
    window.sessionStorage.clear()
  })

  async function fill(type) {
    await vm.openDialog(type)
    Object.assign(vm.form, { goodsId: '9007199254740993', quantity: 3, remark: 'test' })
  }

  it('提交中禁用按钮，双击和弹窗关闭后的迟到点击只发一次请求', async() => {
    await fill('out')
    let answer
    request.mockImplementationOnce(() => new Promise(resolve => { answer = resolve }))
    const first = vm.submit()
    await vm.submit()
    await Vue.nextTick()
    expect(vm.submitting).toBe(true)
    expect(vm.$el.querySelector('.dialog-footer .el-button--primary').disabled).toBe(true)
    expect(movements()).toHaveLength(1)
    answer({ code: 1, data: '出库成功' })
    await first
    await vm.submit()
    expect(movements()).toHaveLength(1)
    expect(vm.pending).toBeNull()
    expect(vm.form.requestId).toBe('')
    expect(vm.dialogVisible).toBe(false)
  })

  it('超时保留单号，重试复用原出库内容，新操作生成新单号', async() => {
    await fill('out')
    request.mockRejectedValueOnce(new Error('timeout'))
    await vm.submit()
    expect(vm.retrying).toBe(true)
    await vm.submit()
    await fill('out')
    await vm.submit()
    const [first, retry, next] = movements()
    expect(first).toMatchObject({ url: '/stock/out', data: {
      goodsId: '9007199254740993', quantity: 3, requestId: expect.stringMatching(/^[a-f0-9]{32}$/)
    }})
    expect(retry).toEqual(first)
    expect(next.data.requestId).not.toBe(first.data.requestId)
  })

  it('刷新后能找回原入库请求，切换登录会话无法重放', async() => {
    await fill('in')
    request.mockRejectedValueOnce(new Error('timeout'))
    await vm.submit()
    const other = await page('other-session')
    expect(other.pending).toBeNull()
    const restored = await page()
    restored.resume()
    expect(restored.retrying).toBe(true)
    await restored.submit()
    const [first, retry] = movements()
    expect(first.url).toBe('/stock/in')
    expect(retry).toEqual(first)
    expect((await page()).pending).toBeNull()
  })

  it('只有确认发起新操作后才更换未核实的业务标识', async() => {
    vm.$confirm = jest.fn().mockRejectedValueOnce(new Error('cancel')).mockResolvedValueOnce(true)
    await fill('in')
    request.mockRejectedValueOnce(new Error('timeout'))
    await vm.submit()
    vm.$set(vm, 'dialogVisible', false)
    await vm.openDialog('out')
    expect(vm.dialogVisible).toBe(false)
    expect(vm.pending.form.requestId).toBe(movements()[0].data.requestId)
    await fill('out')
    await vm.submit()
    expect(movements()[1].data.requestId).not.toBe(movements()[0].data.requestId)
    expect(movements()[1].url).toBe('/stock/out')
  })
})
