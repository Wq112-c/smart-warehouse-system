<template>
  <div class="app-container">
    <header class="page-heading">
      <div>
        <h1>个人信息</h1>
        <p>下单时将使用这里保存的收货人和地址</p>
      </div>
    </header>
    <section class="data-panel profile">
      <div class="identity">
        <span>{{ avatarText }}</span>
        <div>
          <h2>{{ form.name || '我的资料' }}</h2>
          <p>{{ $store.getters.management ? '管理端' : '采购客户端' }}</p>
        </div>
      </div>
      <el-form ref="profileForm" :model="form" :rules="rules" label-position="top">
        <div class="profile-fields">
          <section>
            <h3><i class="el-icon-user" /> 基本资料</h3>
            <el-form-item label="姓名" prop="name">
              <el-input v-model.trim="form.name" placeholder="请输入姓名" clearable />
            </el-form-item>

            <el-form-item label="登录手机号" prop="phone">
              <el-input v-model.trim="form.phone" type="tel" maxlength="11" placeholder="请输入手机号" clearable />
              <div class="phone-note">更改后请使用新手机号登录</div>
            </el-form-item>

            <el-form-item label="性别" prop="sex">
              <el-radio-group v-model="form.sex">
                <el-radio label="男">男</el-radio>
                <el-radio label="女">女</el-radio>
              </el-radio-group>
            </el-form-item>
          </section>
          <section>
            <h3><i class="el-icon-location-outline" /> 收货信息</h3>
            <el-form-item label="收货人" prop="consignee">
              <el-input v-model.trim="form.consignee" placeholder="请输入收货人姓名" clearable />
            </el-form-item>

            <el-form-item label="收货地址" prop="address">
              <el-input v-model.trim="form.address" type="textarea" :rows="3" placeholder="请输入收货地址" />
            </el-form-item>
          </section>
        </div>
        <footer>
          <el-button :disabled="loading" @click="resetForm">重置</el-button>
          <el-button type="primary" :loading="loading" @click="submit">保存资料</el-button>
        </footer>
      </el-form>
    </section>
  </div>
</template>

<script>
import { getProfile, updateProfile } from '@/api/user'

export default {
  name: 'Profile',
  data() {
    const validatePhone = (rule, value, callback) => {
      if (!value || !/^1[3-9]\d{9}$/.test(value)) {
        callback(new Error('请输入正确的手机号'))
      } else {
        callback()
      }
    }
    return {
      loading: false,
      form: {
        id: null,
        username: '',
        name: '',
        phone: '',
        sex: '',
        consignee: '',
        address: ''
      },
      rules: {
        name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
        phone: [{ required: true, validator: validatePhone, trigger: 'blur' }],
        sex: [{ required: true, message: '请选择性别', trigger: 'change' }],
        consignee: [{ required: true, message: '请输入收货人', trigger: 'blur' }],
        address: [{ required: true, message: '请输入收货地址', trigger: 'blur' }]
      }
    }
  },
  computed: {
    avatarText() {
      return (this.form.name || this.form.username || '用').charAt(0)
    }
  },
  created() {
    this.loadProfile()
  },
  methods: {
    async loadProfile() {
      this.loading = true
      try {
        const res = await getProfile()
        if (res && res.data) {
          const data = res.data
          this.form = {
            id: data.id,
            username: data.username || '',
            name: data.name || '',
            phone: data.phone || '',
            sex: data.sex || '',
            consignee: data.consignee || '',
            address: data.address || ''
          }
        }
      } finally {
        this.loading = false
      }
    },
    submit() {
      this.$refs.profileForm.validate(async valid => {
        if (!valid) {
          return
        }
        this.loading = true
        try {
          await updateProfile({
            name: this.form.name,
            phone: this.form.phone,
            sex: this.form.sex,
            consignee: this.form.consignee,
            address: this.form.address
          })
          this.$message.success('保存成功')
          await this.$store.dispatch('user/getInfo')
          await this.loadProfile()
        } finally {
          this.loading = false
        }
      })
    },
    resetForm() {
      this.form = {
        id: null,
        username: '',
        name: '',
        phone: '',
        sex: '',
        consignee: '',
        address: ''
      }
      this.loadProfile()
    }
  }
}
</script>

<style scoped lang="scss">
@import '~@/styles/variables';

.profile { overflow: hidden; }
.identity {
  display: flex; gap: 16px; align-items: center; padding: 24px 32px;
  background: linear-gradient(105deg, #e1f6ef, #f4faf9);
  span { width: 58px; flex-shrink: 0; line-height: 58px; font-size: 23px; color: #fff; background: $brand; text-align: center; border-radius: 50%; }
  h2 { font-size: 20px; overflow-wrap: anywhere; }
  p { color: #4f7773; font-size: 13px; margin-top: 4px; }
}
.profile-fields {
  padding: 28px 32px 10px;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6%;
  h3 { font-size: 17px; margin-bottom: 16px; }
  i { color: $brand; }
  .phone-note { color: $muted; line-height: 1.4; font-size: 12px; margin-top: 6px; }
}
footer { border-top: 1px solid $line; padding: 16px 32px; text-align: right; }
@media (max-width: 800px) {
  .identity, footer, .profile-fields { padding: 18px; }
  .profile-fields { grid-template-columns: minmax(0, 1fr); gap: 4px; }
}
</style>
