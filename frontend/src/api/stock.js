import request from '@/utils/request'

// 分页查询库存列表（表格用，带pageNum pageSize keyword）
export function getStockList(params) {
  return request({
    url: '/stock/list',
    method: 'get',
    params
  })
}

// 查询全部库存（下拉选择用）
export function getAllStock() {
  return request({
    url: '/stock/all',
    method: 'get'
  })
}

// 入库
export function stockIn(data) {
  return request({
    url: '/stock/in',
    method: 'post',
    data
  })
}

// 出库
export function stockOut(data) {
  return request({
    url: '/stock/out',
    method: 'post',
    data
  })
}
export function getStockRecord(goodsId) {
  return request({
    url: `/stock/record/${goodsId}`,
    method: 'get'
  })
}
