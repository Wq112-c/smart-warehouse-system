import Vue from 'vue'
import Router from 'vue-router'
Vue.use(Router)
import Layout from '@/layout'

export const constantRoutes = [
  {
    path: '/register',
    component: () => import('@/views/register/index'),
    hidden: true
  },
  {
    path: '/login',
    component: () => import('@/views/login/index'),
    hidden: true
  },
  {
    path: '/404',
    component: () => import('@/views/404'),
    hidden: true
  },
  {
    path: '/',
    component: Layout,
    redirect: '/dashboard',
    children: [{
      path: 'dashboard',
      name: 'Dashboard',
      component: () => import('@/views/dashboard/index'),
      meta: { portal: 'admin', title: '仓储概览', icon: 'el-icon-odometer' }
    }]
  },
  {
    path: '/client',
    component: Layout,
    redirect: '/client/home',
    children: [
      { path: 'home', name: 'ClientHome', component: () => import('@/views/client/index'), meta: { portal: 'client', title: '采购工作台', icon: 'el-icon-odometer' }},
      { path: 'shop', name: 'ClientShop', component: () => import('@/views/supplier/index'), meta: { portal: 'client', permission: 'supplier:query', title: '供应商选购', icon: 'el-icon-shopping-cart-2' }},
      { path: 'orders', name: 'ClientOrders', component: () => import('@/views/order/index'), meta: { portal: 'client', permission: 'userorder:query', title: '我的订单', icon: 'el-icon-document' }},
      { path: 'materials', name: 'ClientMaterials', component: () => import('@/views/material/index'), meta: { portal: 'client', permission: 'logistics:query', title: '物料目录', icon: 'el-icon-box' }}
    ]
  },
  // 智能助手
  {
    path: '/ai',
    component: Layout,
    redirect: '/ai/index',
    children: [
      {
        path: 'index',
        name: 'AI',
        component: () => import('@/views/ai/index'),
        meta: { permission: 'ai:chat', title: '智能助手', icon: 'el-icon-chat-dot-round' }
      }
    ]
  },
  // 个人信息
  {
    path: '/profile',
    component: Layout,
    redirect: '/profile/index',
    children: [
      {
        path: 'index',
        name: 'Profile',
        component: () => import('@/views/profile/index'),
        meta: { permission: 'user:profile', title: '个人信息', icon: 'el-icon-user' }
      }
    ]
  },
  // 供应商管理
  {
    path: '/supplier',
    component: Layout,
    redirect: '/supplier/index',
    children: [
      {
        path: 'index',
        name: 'Supplier',
        component: () => import('@/views/supplier/index'),
        meta: { permission: 'supplier:query', portal: 'admin', title: '供应商管理', icon: 'el-icon-office-building' }
      }
    ]
  },
  // 订单管理菜单
  {
    path: '/order',
    component: Layout,
    redirect: '/order/index',
    children: [
      {
        path: 'index',
        name: 'Order',
        component: () => import('@/views/order/index'),
        meta: { permission: 'userorder:query', portal: 'admin', title: '订单管理', icon: 'el-icon-document' }
      }
    ]
  },
  // ========库存管理========
  {
    path: '/stock',
    component: Layout,
    redirect: '/stock/index',
    children: [
      {
        path: 'index',
        name: 'StockIndex',
        component: () => import('@/views/stock/index'),
        meta: { permission: 'stock:query', portal: 'admin', title: '库存管理', icon: 'el-icon-box' }
      }
    ]
  },
  // ========新增物料管理========
  {
    path: '/material',
    component: Layout,
    redirect: '/material/index',
    children: [
      {
        path: 'index',
        name: 'Material',
        component: () => import('@/views/material/index.vue'),
        meta: { permission: 'logistics:query', portal: 'admin', title: '物料管理', icon: 'el-icon-collection' }
      }
    ]
  },
  { path: '*', redirect: '/404', hidden: true }
]
const createRouter = () => new Router({
  scrollBehavior: () => ({ y: 0 }),
  routes: constantRoutes
})
const router = createRouter()
export function resetRouter() {
  const newRouter = createRouter()
  router.matcher = newRouter.matcher
}
export default router
