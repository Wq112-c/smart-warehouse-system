<template>
  <auth-layout title="创建账号" description="注册后即可使用手机号登录">
    <el-form ref="registerForm" label-position="top" :model="registerForm" :rules="registerRules">
      <el-form-item prop="phone" label="手机号码">
        <el-input
          id="phone"
          v-model.trim="registerForm.phone"
          prefix-icon="el-icon-mobile-phone"
          placeholder="手机号"
          type="tel"
          maxlength="11"
          autocomplete="tel"
          clearable
        />
      </el-form-item>

      <el-form-item prop="password" label="密码">
        <el-input
          id="password"
          v-model="registerForm.password"
          prefix-icon="el-icon-lock"
          type="password"
          autocomplete="new-password"
          placeholder="密码（至少 6 位）"
          show-password
        />
      </el-form-item>

      <el-form-item prop="confirmPassword" label="确认密码">
        <el-input
          id="confirmPassword"
          v-model="registerForm.confirmPassword"
          prefix-icon="el-icon-lock"
          type="password"
          autocomplete="new-password"
          placeholder="确认密码"
          show-password
          @keyup.enter.native="handleRegister"
        />
      </el-form-item>

      <el-button
        class="submit-btn"
        type="primary"
        :loading="loading"
        @click="handleRegister"
      >创建账号</el-button>
    </el-form>

    <div class="auth-footer">
      <span>已有账号？</span>
      <router-link to="/login">返回登录</router-link>
    </div>
  </auth-layout>
</template>

<script>
import AuthLayout from '@/components/AuthLayout'

export default {
  name: 'Register',
  components: { AuthLayout },
  data() {
    const validateConfirmPassword = (rule, value, callback) => {
      if (value !== this.registerForm.password) {
        callback(new Error('两次输入的密码不一致'))
      } else {
        callback()
      }
    }
    return {
      registerForm: {
        phone: '',
        password: '',
        confirmPassword: ''
      },
      registerRules: {
        phone: [
          { required: true, message: '请输入手机号', trigger: 'blur' },
          { pattern: /^1[3-9]\d{9}$/, message: '请输入正确的手机号', trigger: 'blur' }
        ],
        password: [
          { required: true, message: '请输入密码', trigger: 'blur' },
          { min: 6, message: '密码至少 6 位', trigger: 'blur' }
        ],
        confirmPassword: [
          { required: true, message: '请再次输入密码', trigger: 'blur' },
          { validator: validateConfirmPassword, trigger: 'blur' }
        ]
      },
      loading: false
    }
  },
  methods: {
    handleRegister() {
      if (this.loading) return
      this.$refs.registerForm.validate(valid => {
        if (!valid) {
          return
        }
        this.loading = true
        const { phone, password, confirmPassword } = this.registerForm
        this.$store.dispatch('user/register', { phone, password, confirmPassword })
          .then(() => {
            this.$message.success('注册成功，请登录')
            this.$router.push('/login')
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
