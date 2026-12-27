import request from '@/utils/request'

// 创建订单
export function createOrder(data) {
  return request({
    url: '/user/user/createOrder', // 👈 换成你后端真正的创建订单接口路径
    method: 'post',
    data
  })
}

export function orderOut(orderId) {
  return request.post(`/user/user/out/${orderId}`, null)
}

// 订单分页列表（页面初始化自动调用）
export function getOrderPage(params) {
  return request({ url: '/admin/admin/list', method: 'get', params })
}

// 根据id查询订单详情（查看详情按钮）
export function getOrderById(id) {
  return request({ url: `/user/user/order/${id}`, method: 'get' })
}

// 审核入库
export function auditPass(id) {
  return request({
    url: '/admin/admin/audit/pass/' + id,
    method: 'put'
  })
}

// 审核出库
export function auditOut(orderId) {
  return request({
    url: '/admin/admin/audit/out/' + orderId,
    method: 'put'
  })
}

