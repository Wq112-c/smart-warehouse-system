import Vue from 'vue'
import ElementUI from 'element-ui'
import Supplier from '@/views/supplier/index.vue'
import ShoppingCart from '@/views/supplier/ShoppingCart.vue'
import request from '@/utils/request'
import { pendingOrder, forgetOrder } from '@/views/supplier/orderIntent'
import { setToken, removeToken } from '@/utils/auth'

jest.mock('@/utils/request', () => jest.fn())

const Cart = Vue.extend(ShoppingCart)
const supplierId = '9007199254740993'
const item = { id: '25', materialId: '15', materialName: '物料 A', price: 1.1, num: 3, version: 0 }
const other = { ...item, id: '26', materialId: '16', materialName: '物料 B' }

describe('采购购物车', () => {
  let cart
  beforeAll(() => {
    Vue.use(ElementUI)
    Object.defineProperty(window, 'crypto', { configurable: true, value: require('crypto').webcrypto })
  })
  beforeEach(async() => {
    request.mockReset()
    request.mockResolvedValueOnce({ data: [{ ...item }, { ...other }] })
    cart = new Cart({ propsData: { allowOrder: true, suppliers: [{ id: supplierId, supplierName: '供应商' }] }})
    cart.$mount()
    await cart.open(supplierId)
    await Vue.nextTick()
    expect(request).toHaveBeenCalledWith({ url: '/cart/list', method: 'get' })
    cart.selected.push(cart.items[0])
  })
  afterEach(async() => {
    const pending = await pendingOrder()
    if (pending) forgetOrder(pending.requestId)
    cart.$destroy()
  })

  it('加入时只发送物料 ID 和数量，禁用物料不可加入', async() => {
    const vm = { ...Supplier.methods, $message: { success: jest.fn() }}
    const material = { id: '15', status: 1, buyNum: 3, unitPrice: 1.1 }
    await vm.addMaterialToCart(material)
    expect(request).toHaveBeenLastCalledWith({
      url: '/cart/add', method: 'post', data: { materialId: '15', num: 3 }
    })
    await vm.addMaterialToCart({ ...material, status: 0 })
    expect(request).toHaveBeenCalledTimes(2)
  })

  it('数量按钮更新数据库请求和合计', async() => {
    request.mockResolvedValueOnce({ data: 1 })
    const increase = cart.$el.querySelector('.el-table__body-wrapper .el-input-number__increase')
    increase.dispatchEvent(new window.MouseEvent('mousedown', { button: 0 }))
    document.dispatchEvent(new window.MouseEvent('mouseup'))
    // 等待组件事件中的异步请求完成，再验证服务器返回的版本。
    await new Promise(resolve => setTimeout(resolve, 0))
    await Vue.nextTick()
    expect(request).toHaveBeenLastCalledWith({
      url: '/cart/updateNum', method: 'post', data: { cartId: '25', num: 4, version: 0 }
    })
    expect(cart.total).toBe('4.40')
    const row = cart.items[0]
    expect(row.version).toBe(1)
    request.mockResolvedValueOnce({ data: 2 })
    row.num = 5
    await cart.changeNum(row, 5, 4)
    expect(request).toHaveBeenLastCalledWith({
      url: '/cart/updateNum', method: 'post', data: { cartId: '25', num: 5, version: 1 }
    })
    expect(row.version).toBe(2)
  })

  it('未选供应商时不可结算，重新打开获取最新购物车', async() => {
    request.mockResolvedValueOnce({ data: [{ ...other }] })
    await cart.open(null)
    cart.selected.push(cart.items[0])
    await cart.checkout()
    expect(cart.items.map(row => row.id)).toEqual(['26'])
    expect(request).toHaveBeenCalledTimes(2)
    expect(request).toHaveBeenLastCalledWith({ url: '/cart/list', method: 'get' })
  })

  it('版本冲突后重新获取最新数量与版本，清空勾选且不重放旧修改', async() => {
    const row = cart.items[0]
    request.mockRejectedValueOnce(new Error('购物车已变化'))
      .mockResolvedValueOnce({ data: [{ ...item, num: 6, version: 2 }] })
    row.num = 4
    await cart.changeNum(row, 4, 3)
    expect(request.mock.calls[1][0]).toEqual({
      url: '/cart/updateNum', method: 'post', data: { cartId: '25', num: 4, version: 0 }
    })
    expect(request).toHaveBeenCalledTimes(3)
    expect(request).toHaveBeenLastCalledWith({ url: '/cart/list', method: 'get' })
    expect(cart.items[0]).toMatchObject({ num: 6, version: 2 })
    expect(cart.selected).toHaveLength(0)
    expect(cart.total).toBe('0.00')
    expect(cart.busy).toBe(false)
  })

  it('列表缺少版本时只刷新，不发送无法判断新旧的改量请求', async() => {
    const row = cart.items[0]
    delete row.version
    row.num = 4
    request.mockResolvedValueOnce({ data: [{ ...item, num: 7, version: 3 }] })
    await cart.changeNum(row, 4, 3)
    expect(request).toHaveBeenCalledTimes(2)
    expect(request).toHaveBeenLastCalledWith({ url: '/cart/list', method: 'get' })
    expect(cart.items[0]).toMatchObject({ num: 7, version: 3 })
    expect(cart.selected).toHaveLength(0)
  })

  it('写入成功但响应缺少新版本时重新读库，不能用本地猜测的版本', async() => {
    const row = cart.items[0]
    row.num = 4
    request.mockResolvedValueOnce({ data: null })
      .mockResolvedValueOnce({ data: [{ ...item, num: 5, version: 2 }] })
    await cart.changeNum(row, 4, 3)
    expect(request).toHaveBeenCalledTimes(3)
    expect(request).toHaveBeenLastCalledWith({ url: '/cart/list', method: 'get' })
    expect(cart.items[0]).toMatchObject({ num: 5, version: 2 })
    expect(cart.selected).toHaveLength(0)
  })

  it('修改和重新读取均超时时，恢复旧数量并关闭过期列表', async() => {
    const row = cart.items[0]
    request.mockRejectedValueOnce(new Error('timeout')).mockRejectedValueOnce(new Error('offline'))
    row.num = 4
    await cart.changeNum(row, 4, 3)
    expect(row.num).toBe(3)
    expect(cart.total).toBe('3.30')
    expect(cart.visible).toBe(false)
    expect(cart.busy).toBe(false)
  })

  it('单条删除用路径参数，批量删除用 ID 数组', async() => {
    cart.$confirm = jest.fn().mockResolvedValue(true)
    await cart.remove(cart.items[1])
    expect(request).toHaveBeenLastCalledWith({ url: '/cart/26', method: 'delete' })
    cart.selected.splice(0, cart.selected.length, ...cart.items)
    await cart.remove()
    expect(request).toHaveBeenLastCalledWith({ url: '/cart/batch', method: 'delete', data: ['25'] })
    expect(cart.items).toHaveLength(0)
  })

  it('双击仅发送一次结算请求，携带购物车行和物料 ID，保留长整型字符串', async() => {
    const ordered = jest.fn()
    cart.$on('ordered', ordered)
    request.mockResolvedValueOnce({ data: '9007199254740995' })
    await Promise.all([cart.checkout(), cart.checkout()])
    await cart.checkout() // 成功关闭后，过渡动画期间的迟到点击
    expect(request.mock.calls[1][0]).toMatchObject({
      url: '/user/user/createOrder',
      data: { supplierId, requestId: expect.stringMatching(/^[a-f0-9]{32}$/), goodsList: [{ cartId: '25', goodsId: '15', num: 3, price: 1.1 }] }
    })
    expect(request).toHaveBeenCalledTimes(2)
    expect(ordered).toHaveBeenCalledWith('9007199254740995')
  })

  it('下单失败不删除购物车', async() => {
    request.mockRejectedValueOnce(new Error('下单失败'))
    await cart.checkout()
    expect(request).toHaveBeenCalledTimes(2)
    expect(cart.visible).toBe(true)
    expect(cart.selected).toHaveLength(1)
  })

  it('购物车响应丢失后重试复用原键，价格变化不触发新建单或二次清理', async() => {
    const ordered = jest.fn()
    cart.$on('ordered', ordered)
    request.mockRejectedValueOnce(new Error('timeout')).mockResolvedValueOnce({ data: '42' })
    await cart.checkout()
    const first = request.mock.calls[1][0].data
    expect((await pendingOrder()).requestId).toBe(first.requestId)
    cart.$set(cart.selected[0], 'price', 8)
    await cart.checkout()
    expect(request.mock.calls[2][0].data.requestId).toBe(first.requestId)
    expect(request).toHaveBeenCalledTimes(3)
    expect(ordered).toHaveBeenCalledWith('42')
    expect(cart.visible).toBe(false)
    expect(await pendingOrder()).toBeFalsy()
  })

  it('直接选购超时复用原键，成功后相同商品可以再次购买', async() => {
    const row = { id: '15', buyNum: 3, unitPrice: 8 }
    const vm = { ...Supplier.methods, materialDialogVisible: true, currentSupplier: { id: supplierId }, materialList: [row],
      selectedMaterials: [row], openPayment: jest.fn() }
    request.mockRejectedValueOnce(new Error('timeout')).mockResolvedValueOnce({ data: '41' })
      .mockResolvedValueOnce({ data: '42' })
    await vm.submitPurchaseOrder()
    await vm.submitPurchaseOrder()
    await vm.submitPurchaseOrder() // 关闭中的旧弹窗不能再建单
    expect(request).toHaveBeenCalledTimes(3)
    vm.materialDialogVisible = true
    await vm.submitPurchaseOrder() // 再次打开选购，属于新的购买意图
    const keys = request.mock.calls.slice(1).map(([config]) => config.data.requestId)
    expect(keys[0]).toMatch(/^[a-f0-9]{32}$/)
    expect(keys[1]).toBe(keys[0])
    expect(keys[2]).not.toBe(keys[0])
    expect(vm.openPayment.mock.calls).toEqual([['41'], ['42']])
  })

  it('购物车已清空时，供应商页面仍可重试原请求获取订单编号', async() => {
    request.mockRejectedValueOnce(new Error('timeout')).mockResolvedValueOnce({ data: '52' })
    await cart.checkout()
    const first = request.mock.calls[1][0].data
    const vm = { ...Supplier.methods, openPayment: jest.fn() }
    await vm.restorePending()
    cart.items.splice(0)
    await Promise.all([vm.retryOrder(), vm.retryOrder()])
    expect(request.mock.calls[2][0].data).toEqual(first)
    expect(vm.openPayment).toHaveBeenCalledWith('52')
    expect(vm.pending).toBeFalsy()
    expect(request).toHaveBeenCalledTimes(3)
  })

  it('页面重新加载可找回原请求，另一个登录会话不会取到它', async() => {
    setToken('test-account-A')
    try {
      request.mockRejectedValueOnce(new Error('timeout'))
      await cart.checkout()
      const first = request.mock.calls[1][0].data
      expect(window.sessionStorage.getItem('warehouse.pendingOrder')).not.toContain('test-account-A')
      let reloaded
      jest.isolateModules(() => {
        reloaded = require('@/views/supplier/orderIntent')
      })
      expect(await reloaded.pendingOrder()).toEqual(first)
      setToken('test-account-B')
      expect(await reloaded.pendingOrder()).toBeNull()
      forgetOrder(first.requestId)
    } finally {
      removeToken()
    }
  })

  it('明确放弃未确认的请求后，即使物料相同也生成新标识', async() => {
    request.mockRejectedValueOnce(new Error('timeout')).mockResolvedValueOnce({ data: '60' })
    await cart.checkout()
    const original = request.mock.calls[1][0].data.requestId
    const vm = { ...Supplier.methods, $confirm: jest.fn().mockResolvedValue(true) }
    await vm.restorePending()
    await vm.discardPending()
    expect(vm.pending).toBeFalsy()
    await cart.checkout()
    expect(request.mock.calls[2][0].data.requestId).not.toBe(original)
  })

  it('在新增供应商旁打开购物车，创建后读取主表与明细，确认时只提交一次原订单 ID', async() => {
    const supplier = { id: supplierId, supplierName: '供应商' }
    const orderId = '9007199254740995'
    request.mockReset()
    request.post = jest.fn().mockResolvedValue({ code: 1 })
    request.mockResolvedValueOnce({ data: { records: [supplier], total: 1 }})
      .mockResolvedValueOnce({ data: [supplier] })
      .mockResolvedValueOnce({ data: [{ ...item }, { ...other }] })
      .mockResolvedValueOnce({ data: orderId })
      .mockResolvedValueOnce({ data: {
        id: orderId, status: 0, orderNumber: 'PO123', totalAmount: 6.6,
        itemList: [item, other].map(row => ({ ...row, subtotal: 3.3 }))
      }})
    const Page = Vue.extend(Supplier)
    const page = new Page({
      beforeCreate() {
        this.$store = { getters: { can: () => true }}
        this.$route = { query: {}}
      }
    }).$mount()
    try {
      await Vue.nextTick()
      const buttons = page.$el.querySelectorAll('.supplier-actions button')
      expect(Array.from(buttons, btn => btn.textContent.trim())).toEqual(['查看购物车', '新增供应商'])
      buttons[0].click()
      await new Promise(resolve => setTimeout(resolve, 0))
      const dialog = page.$refs.cart
      expect(dialog.visible).toBe(true)
      dialog.$set(dialog, 'supplierId', supplierId)
      expect(dialog.items).toHaveLength(2)
      expect(dialog.busy).toBe(false)
      dialog.selected.push(...dialog.items)
      await dialog.checkout()
      await new Promise(resolve => setTimeout(resolve, 0))
      expect(request.mock.calls[3][0].data.goodsList).toEqual([
        { cartId: '25', goodsId: '15', num: 3, price: 1.1 }, { cartId: '26', goodsId: '16', num: 3, price: 1.1 }
      ])
      expect(request).toHaveBeenLastCalledWith({ url: '/user/user/order/' + orderId, method: 'get' })
      expect(page.orderInfo.itemList).toHaveLength(2)
      expect(page.payDialogVisible).toBe(true)
      await Promise.all([page.handlePayConfirm(), page.handlePayConfirm()])
      expect(request.post).toHaveBeenCalledTimes(1)
      expect(request.post).toHaveBeenCalledWith('/user/user/out/' + orderId, null)
      expect(page.payDialogVisible).toBe(false)
    } finally {
      page.$destroy()
    }
  })
})
