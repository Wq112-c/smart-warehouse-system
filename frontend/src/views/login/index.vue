<template>
  <auth-layout title="欢迎回来" description="使用手机号登录云栈仓储">
    <el-form ref="loginForm" label-position="top" :model="loginForm" :rules="loginRules">
      <el-form-item prop="phone" label="手机号码">
        <el-input
          id="phone"
          v-model.trim="loginForm.phone"
          prefix-icon="el-icon-mobile-phone"
          type="tel"
          maxlength="11"
          autocomplete="username"
          placeholder="手机号"
          clearable
        />
      </el-form-item>

      <el-form-item prop="password" label="密码">
        <el-input
          id="password"
          v-model="loginForm.password"
          prefix-icon="el-icon-lock"
          type="password"
          autocomplete="current-password"
          placeholder="密码"
          show-password
          @keyup.enter.native="handleLogin"
        />
      </el-form-item>

      <el-button
        class="submit-btn"
        type="primary"
        :loading="loading"
        @click="handleLogin"
      >登录</el-button>
    </el-form>

    <div class="auth-footer">
      <span>还没有账号？</span>
      <router-link to="/register">立即注册</router-link>
    </div>
  </auth-layout>
</template>

<script>
import AuthLayout from '@/components/AuthLayout'

export default {
  name: 'Login',
  components: { AuthLayout },
  data() {
    return {
      loginForm: {
        phone: '',
        password: ''
      },
      loginRules: {
        phone: [
          { required: true, message: '请输入手机号', trigger: 'blur' },
          { pattern: /^1[3-9]\d{9}$/, message: '请输入正确的手机号', trigger: 'blur' }
        ],
        password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
      },
      loading: false,
      redirect: undefined
    }
  },
  watch: {
    $route: {
      handler: function(route) {
        this.redirect = route.query && route.query.redirect
      },
      immediate: true
    }
  },
  methods: {
    handleLogin() {
      if (this.loading) return
      this.$refs.loginForm.validate(valid => {
        if (!valid) {
          return
        }
        this.loading = true
        this.$store.dispatch('user/login', this.loginForm)
          .then(() => {
            this.$router.push({ path: this.redirect || '/' })
          })
          .catch(() => {})
          .finally(() => {
            this.loading = false
          })
      })
    }
  }
}
</script>
