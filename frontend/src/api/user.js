import request from '@/utils/request'

// 注册
export function register(data) {
  return request({
    url: '/user/register',
    method: 'post',
    data
  })
}

// 登录
export function login(data) {
  return request({
    url: '/user/login',
    method: 'post',
    data
  })
}

// 获取当前登录用户信息
export function getInfo() {
  return request({
    url: '/user/info',
    method: 'get'
  })
}

// 获取个人资料
export function getProfile() {
  return request({
    url: '/user/profile',
    method: 'get'
  })
}

// 完善/修改个人资料
export function updateProfile(data) {
  return request({
    url: '/user/profile',
    method: 'put',
    data
  })
}

// 退出登录
export function logout() {
  return request({
    url: '/user/logout',
    method: 'post'
  })
}
