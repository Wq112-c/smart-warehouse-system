import { shallowMount } from '@vue/test-utils'
import OrderIndex from '@/views/order/index.vue'
import { getOrderPage, getOrderById, auditPass, auditOut } from '@/api/order'

jest.mock('@/api/order', () => ({
  getOrderPage: jest.fn(),
  getOrderById: jest.fn(),
  auditPass: jest.fn(),
  auditOut: jest.fn()
}))

const order = {
  id: '9007199254741089', orderNumber: 'TEST-89', totalAmount: 13, status: 1, createTime: '2025-01-01T00:01:29'
}
const detail = {
  ...order, consignee: '演示用户', address: '一号库', phone: '000',
  itemList: [{ materialName: '纸箱', num: 1, price: 8, subtotal: 8 }]
}

function mountPage(management) {
  return shallowMount(OrderIndex, {
    mocks: {
      $store: { getters: { management, can: () => management }},
      $message: { success: jest.fn(), error: jest.fn() }
    },
    stubs: ['el-button', 'el-dialog', 'el-table', 'el-table-column', 'el-tag', 'el-pagination'],
    directives: { loading: () => {} }
  })
}

describe('订单摘要与按需详情', () => {
  let wrapper
  beforeEach(() => {
    jest.resetAllMocks()
    getOrderPage.mockResolvedValue({ data: { records: [order], total: '60' }})
  })
  afterEach(() => wrapper.destroy())

  for (const management of [true, false]) {
    it((management ? '管理端' : '客户端') + '翻页和切换每页数量都不加载明细', async() => {
      wrapper = mountPage(management)
      await new Promise(resolve => setTimeout(resolve, 0))
      expect(getOrderPage).toHaveBeenCalledWith({ page: 1, pageSize: 10 })
      expect(wrapper.vm.tableData).toEqual([order])
      expect(wrapper.vm.total).toBe(60)
      await wrapper.vm.loadList(2)
      expect(getOrderPage).toHaveBeenLastCalledWith({ page: 2, pageSize: 10 })
      wrapper.vm.handleSizeChange(50)
      await wrapper.vm.$nextTick()
      expect(getOrderPage).toHaveBeenLastCalledWith({ page: 1, pageSize: 50 })
      expect(getOrderById).not.toHaveBeenCalled()
    })
  }

  it('连续点击只请求一次，完整字符串 ID 不丢失，关闭后允许再查', async() => {
    wrapper = mountPage(false)
    let resolve
    getOrderById.mockReturnValueOnce(new Promise(done => { resolve = done }))
    const first = wrapper.vm.openDetail(order)
    expect(wrapper.vm.detailLoadingId).toBe(order.id)
    await wrapper.vm.openDetail(order)
    expect(getOrderById).toHaveBeenCalledTimes(1)
    expect(getOrderById).toHaveBeenCalledWith(order.id)
    resolve({ data: detail })
    await first
    expect(wrapper.vm.orderInfo.itemList).toEqual(detail.itemList)
    expect(wrapper.vm.detailDialogVisible).toBe(true)
    expect(wrapper.vm.detailLoadingId).toBeNull()
    expect(wrapper.text()).toContain(detail.consignee)
    await wrapper.setData({ detailDialogVisible: false })
    getOrderById.mockResolvedValueOnce({ data: detail })
    await wrapper.vm.openDetail(order)
    expect(getOrderById).toHaveBeenCalledTimes(2)
  })

  it('详情失败不会弹出上次结果，再次点击可重试', async() => {
    wrapper = mountPage(true)
    wrapper.vm.orderInfo = detail
    getOrderById.mockRejectedValueOnce(new Error('timeout')).mockResolvedValueOnce({ data: detail })
    await wrapper.vm.openDetail(order)
    expect(wrapper.vm.orderInfo).toBeNull()
    expect(wrapper.vm.detailDialogVisible).toBe(false)
    expect(wrapper.vm.detailLoadingId).toBeNull()
    await wrapper.vm.openDetail(order)
    expect(wrapper.vm.detailDialogVisible).toBe(true)
  })

  it('审核只传订单 ID，成功后刷新当前页，不发详情请求', async() => {
    wrapper = mountPage(true)
    await wrapper.vm.loadList(2)
    auditPass.mockResolvedValueOnce({})
    auditOut.mockResolvedValueOnce({})
    await wrapper.vm.auditPass(order.id)
    await wrapper.vm.auditOut(order.id)
    expect(auditPass).toHaveBeenCalledWith(order.id)
    expect(auditOut).toHaveBeenCalledWith(order.id)
    expect(getOrderPage).toHaveBeenCalledTimes(4)
    expect(getOrderPage).toHaveBeenLastCalledWith({ page: 2, pageSize: 10 })
    expect(getOrderById).not.toHaveBeenCalled()
  })
})
