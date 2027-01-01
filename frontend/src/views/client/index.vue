<template>
  <div class="app-container client-home">
    <header class="welcome">
      <div>
        <h1>采购工作台</h1>
        <p>{{ $store.getters.name }}，欢迎回来</p>
        <el-button v-if="can('supplier:query') && can('logistics:query')" type="primary" @click="$router.push('/client/shop')">
          开始选购 <i class="el-icon-right" />
        </el-button>
      </div>
      <img src="/warehouse.svg" alt="">
    </header>
    <workspace-links />
    <recent-orders v-if="can('userorder:query')" />
  </div>
</template>

<script>
import RecentOrders from '@/components/RecentOrders'
import WorkspaceLinks from '@/components/WorkspaceLinks'

export default {
  name: 'ClientHome',
  components: { RecentOrders, WorkspaceLinks },
  computed: {
    can() { return this.$store.getters.can }
  }
}
</script>

<style scoped lang="scss">
.client-home { display: grid; gap: 20px; }
.welcome {
  position: relative;
  isolation: isolate;
  display: flex;
  align-items: center;
  padding: 34px 38px;
  border: 1px solid #cbe9df;
  border-radius: 16px;
  color: #10443f;
  background: linear-gradient(112deg, #d4f3e8, #ecfaf6 60%, #d0efe6);
  overflow: hidden;
  h1 { font-size: 27px; }
  p { margin: 6px 0 22px; color: #446e6a; overflow-wrap: anywhere; }
  img { position: absolute; right: 7%; top: 4%; height: 96%; z-index: -1; }
  div { width: 52%; }
}
@media (max-width: 700px) {
  .client-home { gap: 14px; }
  .welcome {
    padding: 20px;
    h1 { font-size: 21px; }
    img { right: -3%; width: 51%; }
  }
}
</style>
