import request from '@/utils/request'

// export function getSupplierList() {
//   return request({
//     url: '/admin/supplier',
//     method: 'get'
//   })
// }

export function addSupplier(data) {
  return request({
    url: '/admin/supplier',
    method: 'post',
    data
  })
}
// 删除供应商
export function deleteSupplier(id) {
  return request({
    url: '/admin/supplier', // 路径后面不要拼 /${id}
    method: 'delete',
    params: { ids: id } // 用 params 传参，会自动变成 /admin/supplier?ids=7
  })
}
// 修改供应商
export function updateSupplier(data) {
  return request({
    url: '/admin/supplier',
    method: 'put',
    data
  })
}

// 根据 ID 查询详情
export function getSupplierById(id) {
  return request({
    // 使用反引号把 id 拼接到路径最后，比如 /admin/supplier/5
    url: `/admin/supplier/${id}`,
    method: 'get'
  })
}
export function getSupplierList(params) {
  return request({
    url: '/admin/supplier/page',
    method: 'get',
    params: params
  })
}
// 获取全部供应商（Redis缓存，下拉使用）
export function getSupplierAll() {
  return request({
    url: '/admin/supplier/listAll',
    method: 'get'
  })
}
