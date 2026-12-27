import Vue from 'vue'
import ElementUI from 'element-ui'
import Supplier from '@/views/supplier/index.vue'
import ShoppingCart from '@/views/supplier/ShoppingCart.vue'
import request from '@/utils/request'

jest.mock('@/utils/request', () => jest.fn())

const Cart = Vue.extend(ShoppingCart)
const supplierId = '9007199254740993'
const item = { id: '25', materialId: '15', materialName: '物料 A', price: 1.1, num: 3 }
const other = { ...item, id: '26', materialId: '16', materialName: '物料 B' }

describe('采购购物车', () => {
  let cart
  beforeAll(() => {
    Vue.use(ElementUI)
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
  afterEach(() => {
    cart.$destroy()
  })

  it('加入时发送物料 ID、数量与单价，禁用物料不可加入', async() => {
    const vm = { ...Supplier.methods, $message: { success: jest.fn() }}
    const material = { id: '15', status: 1, buyNum: 3, unitPrice: 1.1 }
    await vm.addMaterialToCart(material)
    expect(request).toHaveBeenLastCalledWith({
      url: '/cart/add', method: 'post', data: { materialId: '15', num: 3, price: 1.1 }
    })
    await vm.addMaterialToCart({ ...material, status: 0 })
    expect(request).toHaveBeenCalledTimes(2)
  })

  it('数量按钮更新数据库请求和合计', async() => {
    const increase = cart.$el.querySelector('.el-table__body-wrapper .el-input-number__increase')
    increase.dispatchEvent(new window.MouseEvent('mousedown', { button: 0 }))
    document.dispatchEvent(new window.MouseEvent('mouseup'))
    await Vue.nextTick()
    expect(request).toHaveBeenLastCalledWith({
      url: '/cart/updateNum', method: 'post', data: { cartId: '25', num: 4 }
    })
    expect(cart.total).toBe('4.40')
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

  it('修改数量使用购物车 ID，失败后恢复数量和合计', async() => {
    const row = cart.items[0]
    request.mockRejectedValueOnce(new Error('更新失败'))
    row.num = 4
    await cart.changeNum(row, 4, 3)
    expect(request).toHaveBeenLastCalledWith({
      url: '/cart/updateNum', method: 'post', data: { cartId: '25', num: 4 }
    })
    expect(row.num).toBe(3)
    expect(cart.total).toBe('3.30')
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

  it('仅结算选中项，订单传物料 ID，清理传购物车 ID，保留长整型字符串', async() => {
    const ordered = jest.fn()
    cart.$on('ordered', ordered)
    request.mockResolvedValueOnce({ data: '9007199254740995' })
    await Promise.all([cart.checkout(), cart.checkout()])
    expect(request.mock.calls[1][0]).toMatchObject({
      url: '/user/user/createOrder',
      data: { supplierId, goodsList: [{ goodsId: '15', num: 3, price: 1.1 }] }
    })
    expect(request).toHaveBeenLastCalledWith({ url: '/cart/batch', method: 'delete', data: ['25'] })
    expect(request).toHaveBeenCalledTimes(3)
    expect(ordered).toHaveBeenCalledWith('9007199254740995')
  })

  it('下单失败不删除购物车', async() => {
    request.mockRejectedValueOnce(new Error('下单失败'))
    await cart.checkout()
    expect(request).toHaveBeenCalledTimes(2)
    expect(cart.visible).toBe(true)
    expect(cart.selected).toHaveLength(1)
  })

  it('订单创建后清理失败仍能支付', async() => {
    const ordered = jest.fn()
    cart.$on('ordered', ordered)
    request.mockResolvedValueOnce({ data: '42' }).mockRejectedValueOnce(new Error('移除失败'))
    await cart.checkout()
    expect(ordered).toHaveBeenCalledWith('42')
    expect(cart.visible).toBe(false)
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
      .mockResolvedValueOnce({ code: 1 })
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
        { goodsId: '15', num: 3, price: 1.1 }, { goodsId: '16', num: 3, price: 1.1 }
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
