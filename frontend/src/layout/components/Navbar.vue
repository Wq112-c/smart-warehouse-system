<template>
  <header class="navbar">
    <hamburger :is-active="sidebar.opened" @toggleClick="toggleSideBar" />
    <breadcrumb class="breadcrumb-container" />
    <div class="portal">{{ management ? '管理端' : '客户端' }}</div>
    <el-dropdown trigger="click">
      <button type="button" class="account">
        <img v-if="avatar" :src="avatar" alt="">
        <span v-else class="initial">{{ displayName.slice(0, 1) }}</span>
        <strong>{{ displayName }}</strong>
        <i class="el-icon-arrow-down" />
      </button>
      <el-dropdown-menu slot="dropdown">
        <router-link :to="management ? '/dashboard' : '/client/home'">
          <el-dropdown-item icon="el-icon-house">返回首页</el-dropdown-item>
        </router-link>
        <router-link v-if="$store.getters.can('user:profile')" to="/profile/index">
          <el-dropdown-item icon="el-icon-user">个人中心</el-dropdown-item>
        </router-link>
        <el-dropdown-item divided icon="el-icon-switch-button" @click.native="logout">退出登录</el-dropdown-item>
      </el-dropdown-menu>
    </el-dropdown>
  </header>
</template>

<script>
import { mapGetters } from 'vuex'
import Breadcrumb from '@/components/Breadcrumb'
import Hamburger from '@/components/Hamburger'

export default {
  components: { Breadcrumb, Hamburger },
  computed: {
    ...mapGetters(['sidebar', 'avatar', 'name', 'management']),
    displayName() {
      return this.name || '用户'
    }
  },
  methods: {
    toggleSideBar() {
      this.$store.dispatch('app/toggleSideBar')
    },
    async logout() {
      await this.$store.dispatch('user/logout').catch(() => {})
      this.$router.push({ path: '/login', query: { redirect: this.$route.fullPath }})
    }
  }
}
</script>

<style scoped lang="scss">
@import '~@/styles/variables';

.navbar {
  height: $header-height;
  display: flex;
  align-items: center;
  padding: 0 28px 0 20px;
  background: #fff;
  border-bottom: 1px solid $line;
}
.portal {
  margin-left: auto;
  padding: 3px 10px;
  font-size: 12px;
  color: $brand;
  background: #edf8f5;
  border-radius: 6px;
}
.account {
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 0 0 0 20px;
  margin-left: 20px;
  background: none;
  border: 0;
  border-left: 1px solid $line;
  color: $ink;
  cursor: pointer;
  strong { font-weight: 500; max-width: 140px; white-space: nowrap; text-overflow: ellipsis; overflow: hidden; }
  .initial, img {
    width: 33px;
    height: 33px;
    border-radius: 50%;
    background: #125f59;
    color: white;
    line-height: 33px;
  }
  i { color: $muted; font-size: 12px; }
}
@media (max-width: 650px) {
  .navbar { padding: 0 14px 0 8px; }
  .account { margin-left: 10px; padding-left: 10px; gap: 6px; }
  .account strong { display: none; }
}
</style>
