import router from './router'
import store from './store'
import { Message } from 'element-ui'
import NProgress from 'nprogress'
import 'nprogress/nprogress.css'
import { getToken } from '@/utils/auth'
import getPageTitle from '@/utils/get-page-title'
import { allowed, homePath } from '@/utils/access'

NProgress.configure({ showSpinner: false })

router.beforeEach(async(to, from, next) => {
  NProgress.start()
  document.title = getPageTitle(to.meta.title)
  const publicPage = ['/login', '/register'].includes(to.path)
  if (!getToken()) {
    return publicPage ? next() : next({ path: '/login', query: { redirect: to.fullPath }})
  }
  if (!store.state.user.loaded) {
    try {
      await store.dispatch('user/getInfo')
    } catch (error) {
      await store.dispatch('user/resetToken')
      Message.error('登录已失效，请重新登录')
      return next('/login')
    }
  }
  const permissions = store.getters.permissions
  if (publicPage || !allowed(to.meta, permissions)) {
    return next({ path: homePath(permissions), replace: true })
  }
  next()
})

router.afterEach(() => NProgress.done())
