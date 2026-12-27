<template>
  <div class="app-container">
    <h2>采购工作台</h2>
    <p>{{ $store.getters.name }}，欢迎使用采购客户端</p>
    <div class="actions">
      <router-link v-for="link in links" :key="link.path" :to="link.path" class="entry">
        <i :class="link.icon" />
        <strong>{{ link.title }}</strong>
        <span>{{ link.description }}</span>
      </router-link>
    </div>
    <template v-if="can('userorder:query')">
      <h3>最近订单</h3>
      <el-table :data="orders" empty-text="还没有订单，可前往供应商选购">
        <el-table-column label="订单号" prop="orderNumber" min-width="180" />
        <el-table-column label="金额（元）" prop="totalAmount" />
        <el-table-column label="创建时间" prop="createTime" min-width="170" />
        <el-table-column label="状态">
          <template slot-scope="{ row }">{{ statuses[row.status] }}</template>
        </el-table-column>
      </el-table>
    </template>
  </div>
</template>

<script>
import { getOrderPage } from '@/api/order'
export default {
  name: 'ClientHome',
  data() {
    return {
      orders: [],
      statuses: ['待付款', '已付款待入库', '审核驳回', '入库完成', '已取消', '出库完成']
    }
  },
  computed: {
    can() { return this.$store.getters.can },
    links() {
      return [
        { title: '供应商选购', path: '/client/shop', permission: 'supplier:query', icon: 'el-icon-goods', description: '选择供应商和采购物料' },
        { title: '购物车', path: '/client/shop?cart=1', permission: 'cart:manage', icon: 'el-icon-shopping-cart-2', description: '调整数量、合并下单' },
        { title: '我的订单', path: '/client/orders', permission: 'userorder:query', icon: 'el-icon-document', description: '查看明细和处理进度' }
      ].filter(link => this.can(link.permission) && (link.permission !== 'cart:manage' || this.can('supplier:query')))
    }
  },
  async created() {
    if (this.can('userorder:query')) {
      const res = await getOrderPage({ page: 1, pageSize: 5 })
      this.orders = res.data.records || []
    }
  }
}
</script>

<style scoped>
.actions { display:flex; flex-wrap:wrap; gap:16px; margin:24px 0 32px; }
.entry { flex:1 1 180px; display:grid; gap:10px; border:1px solid #dbe5ef; border-radius:10px; padding:22px; background:#fff; }
.entry:hover { border-color:#409eff; }
.entry i { font-size:28px; color:#216bc4; }
.entry span, p { color:#606b7c; font-size:14px; }
</style>
