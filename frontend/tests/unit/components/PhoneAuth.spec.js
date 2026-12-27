import Vue from 'vue'
import ElementUI from 'element-ui'
import Register from '@/views/register/index.vue'
import Login from '@/views/login/index.vue'
import user from '@/store/modules/user'
import { login } from '@/api/user'

jest.mock('@/api/user', () => ({ login: jest.fn() }))
jest.mock('@/router', () => ({}))
jest.mock('@/utils/auth', () => ({ getToken: jest.fn(), setToken: jest.fn() }))

describe('手机号注册与登录', () => {
  beforeAll(() => {
    Vue.use(ElementUI)
    Vue.component('router-link', { render: h => h('a') })
  })

  it('注册表单只提交手机号、密码和确认密码', async() => {
    const Page = Vue.extend(Register)
    const page = new Page()
    page.$store = { dispatch: jest.fn().mockResolvedValue({}) }
    page.$router = { push: jest.fn() }
    page.$mount()
    const fields = Array.from(page.$el.querySelectorAll('input'), input => input.placeholder)
    expect(fields).toEqual(['手机号', '密码（至少 6 位）', '确认密码'])
    const form = { phone: '13800000000', password: 'test-only', confirmPassword: 'test-only' }
    Object.assign(page.registerForm, form)
    page.handleRegister()
    await Vue.nextTick()
    expect(page.$store.dispatch).toHaveBeenCalledWith('user/register', form)
    page.$destroy()
  })

  it('登录使用手机号，且拒绝非手机号', async() => {
    const { loginForm, loginRules } = Login.data()
    expect(Object.keys(loginForm)).toEqual(['phone', 'password'])
    expect(loginRules.phone[1].pattern.test('admin')).toBe(false)
    login.mockResolvedValue({ data: { token: 'test' }})
    const form = { phone: '13800000000', password: 'test-only' }
    await user.actions.login({ commit: jest.fn() }, form)
    expect(login).toHaveBeenCalledWith(form)
  })
})
