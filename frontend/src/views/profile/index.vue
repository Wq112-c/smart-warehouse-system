<template>
  <div class="profile-container">
    <div class="profile-panel">
      <div class="profile-head">
        <div class="profile-avatar">{{ avatarText }}</div>
        <div>
          <h2>{{ form.name || '我的资料' }}</h2>
          <p>完善个人信息后，下单时可直接使用收货人信息和地址</p>
        </div>
      </div>

      <el-form ref="profileForm" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="姓名" prop="name">
          <el-input v-model.trim="form.name" placeholder="请输入姓名" clearable />
        </el-form-item>

        <el-form-item label="登录手机号" prop="phone">
          <el-input v-model.trim="form.phone" maxlength="11" placeholder="请输入手机号" clearable />
        </el-form-item>

        <el-form-item label="性别" prop="sex">
          <el-radio-group v-model="form.sex">
            <el-radio label="男">男</el-radio>
            <el-radio label="女">女</el-radio>
          </el-radio-group>
        </el-form-item>

        <el-form-item label="收货人" prop="consignee">
          <el-input v-model.trim="form.consignee" placeholder="请输入收货人姓名" clearable />
        </el-form-item>

        <el-form-item label="收货地址" prop="address">
          <el-input v-model.trim="form.address" type="textarea" :rows="3" placeholder="请输入收货地址" />
        </el-form-item>

        <el-form-item>
          <el-button type="primary" :loading="loading" @click="submit">保存资料</el-button>
          <el-button @click="resetForm">重置</el-button>
        </el-form-item>
      </el-form>
    </div>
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

<style scoped>
.profile-container {
  padding: 20px;
}

.profile-panel {
  max-width: 720px;
  margin: 0 auto;
  background: #fff;
  border: 1px solid #eef1f6;
  border-radius: 8px;
  padding: 28px;
}

.profile-head {
  display: flex;
  align-items: center;
  margin-bottom: 24px;
}

.profile-avatar {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  background: #2f54eb;
  color: #fff;
  font-size: 24px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 16px;
}

.profile-head h2 {
  margin: 0 0 6px;
  font-size: 20px;
  color: #1f2d3d;
}

.profile-head p {
  margin: 0;
  font-size: 13px;
  color: #8a94a6;
}
</style>
