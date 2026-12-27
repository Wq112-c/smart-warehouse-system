import request from '@/utils/request'

// 分页查询
export function getMaterialPage(params) {
  return request({
    url: '/admin/material/page',
    method: 'get',
    params
  })
}
// 新增
export function addMaterial(data) {
  return request({
    url: '/admin/material',
    method: 'post',
    data
  })
}
// 修改
export function updateMaterial(data) {
  return request({
    url: '/admin/material',
    method: 'put',
    data
  })
}
// 删除
export function deleteMaterial(ids) {
  return request({
    url: '/admin/material',
    method: 'delete',
    params: { ids }
  })
}
