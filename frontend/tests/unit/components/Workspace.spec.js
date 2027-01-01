import { shallowMount } from '@vue/test-utils'
import Dashboard from '@/views/dashboard/index.vue'
import ClientHome from '@/views/client/index.vue'
import RecentOrders from '@/components/RecentOrders'
import WorkspaceLinks from '@/components/WorkspaceLinks'
import { getHomeStatistics } from '@/api/home'
import { getOrderPage } from '@/api/order'

jest.mock('@/api/home', () => ({ getHomeStatistics: jest.fn() }))
jest.mock('@/api/order', () => ({ getOrderPage: jest.fn() }))

function options(management, permissions) {
  return {
    mocks: { $store: { getters: { management, can: key => permissions.includes(key) }}},
    stubs: ['el-alert', 'el-button', 'router-link'],
    directives: { loading: () => {} }
  }
}

describe('仓储概览与采购工作台', () => {
  beforeEach(() => jest.clearAllMocks())

  it('未授予全量订单权限时不请求全局统计', () => {
    const page = shallowMount(Dashboard, options(true, ['home:statistics']))
    expect(getHomeStatistics).not.toHaveBeenCalled()
    expect(page.find('.metrics').exists()).toBe(false)
    expect(page.find(RecentOrders).exists()).toBe(false)
    page.destroy()
  })

  it('按返回的字符串计数显示完成率，无订单时不显示无效百分比', async() => {
    getHomeStatistics.mockResolvedValue({ data: { orderCount: '8', finishOrderCount: '6' }})
    const page = shallowMount(Dashboard, options(true, ['home:statistics', 'order:listAll']))
    await new Promise(resolve => setTimeout(resolve, 0))
    await page.vm.$nextTick()
    expect(page.find('.ring').text()).toContain('75%')
    await page.setData({ stat: { orderCount: '0', finishOrderCount: '0' }})
    expect(page.vm.rate).toBeNull()
    page.destroy()
  })

  it('客户端只保留有权限的入口，购物车入口包含自动打开参数', () => {
    const page = shallowMount(WorkspaceLinks, options(false, ['supplier:query', 'cart:manage']))
    expect(page.vm.links.map(link => link.path)).toEqual(['/client/shop', '/client/shop?cart=1'])
    page.destroy()
    const home = shallowMount(ClientHome, options(false, ['cart:manage']))
    expect(home.find(RecentOrders).exists()).toBe(false)
    home.destroy()
  })

  it('最近订单加载失败可重试，订单编号保持字符串', async() => {
    getOrderPage.mockRejectedValueOnce(new Error('timeout'))
    const panel = shallowMount(RecentOrders, options(false, ['userorder:query']))
    await new Promise(resolve => setTimeout(resolve, 0))
    expect(panel.vm.failed).toBe(true)
    expect(panel.vm.loading).toBe(false)
    const order = { id: '6', orderNumber: '9007199254740993', status: 3, totalAmount: '123.4' }
    getOrderPage.mockResolvedValueOnce({ data: { records: [order] }})
    await panel.vm.load()
    await panel.vm.$nextTick()
    expect(getOrderPage).toHaveBeenLastCalledWith({ page: 1, pageSize: 5 })
    expect(panel.text()).toContain(order.orderNumber)
    expect(panel.text()).toContain('123.40')
    expect(panel.text()).toContain('入库完成')
    panel.destroy()
  })
})
