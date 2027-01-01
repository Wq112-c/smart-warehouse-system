<template>
  <nav v-if="links.length" class="shortcuts" aria-label="快捷入口">
    <router-link v-for="link in links" :key="link.path" :to="link.path">
      <i :class="link.icon" />
      <span>{{ link.title }}</span>
      <i class="el-icon-arrow-right" />
    </router-link>
  </nav>
</template>

<script>
export default {
  name: 'WorkspaceLinks',
  computed: {
    links() {
      const { management, can } = this.$store.getters
      const items = management ? [
        ['stock:query', '/stock/index', '库存管理', 'el-icon-box'],
        ['userorder:query', '/order/index', '订单管理', 'el-icon-document'],
        ['supplier:query', '/supplier/index', '供应商管理', 'el-icon-truck'],
        ['logistics:query', '/material/index', '物料管理', 'el-icon-collection'],
        ['ai:chat', '/ai/index', '智能助手', 'el-icon-chat-dot-round']
      ] : [
        ['supplier:query', '/client/shop', '供应商选购', 'el-icon-office-building'],
        ['cart:manage', '/client/shop?cart=1', '购物车', 'el-icon-shopping-cart-2'],
        ['userorder:query', '/client/orders', '我的订单', 'el-icon-document'],
        ['logistics:query', '/client/materials', '物料目录', 'el-icon-box']
      ]
      return items.filter(([key]) => can(key) && (key !== 'cart:manage' || can('supplier:query')))
        .map(([, path, title, icon]) => ({ path, title, icon }))
    }
  }
}
</script>

<style scoped lang="scss">
@import '~@/styles/variables';

.shortcuts {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 14px;
  a {
    display: flex;
    gap: 12px;
    align-items: center;
    padding: 18px;
    border-radius: 12px;
    border: 1px solid $line;
    background: #fff;
    font-weight: 500;
    transition: border-color .2s, box-shadow .2s;
    i:first-child { color: $brand; font-size: 21px; }
    i:last-child { margin-left: auto; color: #849da4; }
    &:hover { color: $brand; border-color: #83c4b8; box-shadow: 0 3px 9px rgba($brand, .07); }
  }
}
@media (min-width: 936px) and (max-height: 810px) {
  .shortcuts a { padding: 12px 16px; }
}
@media (max-width: 600px) {
  .shortcuts { grid-template-columns: 1fr 1fr; gap: 10px; }
  .shortcuts a { font-size: 13px; padding: 14px 10px; gap: 7px; }
  .shortcuts a i:last-child { display: none; }
}
</style>
