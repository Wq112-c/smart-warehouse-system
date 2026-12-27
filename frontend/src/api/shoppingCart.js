import request from '@/utils/request'

export function getCart() {
  return request({ url: '/cart/list', method: 'get' })
}

export function addToCart(materialId, num, price) {
  return request({ url: '/cart/add', method: 'post', data: { materialId, num, price }})
}

export function updateCartNum(cartId, num) {
  return request({ url: '/cart/updateNum', method: 'post', data: { cartId, num }})
}

export function removeCartItem(id) {
  return request({ url: `/cart/${id}`, method: 'delete' })
}

export function removeCartItems(ids) {
  return request({ url: '/cart/batch', method: 'delete', data: ids })
}
