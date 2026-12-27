import { allowed, homePath } from '@/utils/access'

test('客户端只能访问获授权的客户端页面', () => {
  const user = ['supplier:query', 'userorder:query', 'cart:manage', 'logistics:query']
  expect(homePath(user)).toBe('/client/home')
  expect(allowed({ portal: 'admin', permission: 'supplier:query' }, user)).toBe(false)
  expect(allowed({ portal: 'client', permission: 'supplier:query' }, user)).toBe(true)
  expect(allowed({ permission: 'stock:query' }, user)).toBe(false)
})

test('仓库员进入管理端但没有购物车和供应商权限', () => {
  const staff = ['order:listAll', 'stock:query', 'stock:in']
  expect(homePath(staff)).toBe('/dashboard')
  expect(allowed({ portal: 'admin', permission: 'stock:query' }, staff)).toBe(true)
  expect(allowed({ permission: 'cart:manage' }, staff)).toBe(false)
  expect(allowed({ permission: 'supplier:query' }, staff)).toBe(false)
  expect(allowed({ portal: 'admin', permission: 'cart:manage' }, [...staff, 'cart:manage'])).toBe(true)
})
