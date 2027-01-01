<template>
  <section v-loading="loading" class="data-panel recent">
    <header>
      <h2>最近订单</h2>
      <router-link :to="management ? '/order/index' : '/client/orders'">查看全部 <i class="el-icon-arrow-right" /></router-link>
    </header>
    <div v-if="failed" class="empty">
      订单暂时无法加载
      <el-button type="text" @click="load">重新加载</el-button>
    </div>
    <div v-else-if="!orders.length" class="empty">
      <i class="el-icon-document" />
      {{ loading ? '正在加载订单' : '暂无订单' }}
    </div>
    <table v-else>
      <thead>
        <tr><th>订单号</th><th>订单金额</th><th>创建时间</th><th>订单状态</th></tr>
      </thead>
      <tbody>
        <tr v-for="row in orders" :key="row.id">
          <td>{{ row.orderNumber }}</td>
          <td>¥{{ money(row.totalAmount) }}</td>
          <td>{{ (row.createTime || '').replace('T', ' ').slice(0, 16) }}</td>
          <td><span class="order-state" :class="'state-' + row.status">{{ statuses[row.status] || '未知状态' }}</span></td>
        </tr>
      </tbody>
    </table>
  </section>
</template>

<script>
import { getOrderPage } from '@/api/order'

export default {
  name: 'RecentOrders',
  data() {
    return {
      loading: false,
      failed: false,
      orders: [],
      statuses: ['待付款', '已付款待入库', '审核驳回', '入库完成', '已取消', '出库完成']
    }
  },
  computed: {
    management() { return this.$store.getters.management }
  },
  created() {
    this.load()
  },
  methods: {
    money(value) {
      return Number(value).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
    },
    async load() {
      if (this.loading) return
      this.loading = true
      this.failed = false
      try {
        const res = await getOrderPage({ page: 1, pageSize: 5 })
        this.orders = res.data.records || []
      } catch (error) {
        this.failed = true
      } finally {
        this.loading = false
      }
    }
  }
}
</script>

<style scoped lang="scss">
@import '~@/styles/variables';

.recent { overflow: hidden; }
header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 19px 22px;
  h2 { font-size: 17px; }
  a { color: $brand; font-size: 13px; }
}
.empty {
  text-align: center;
  display: grid;
  place-content: center;
  min-height: 195px;
  color: $muted;
  i { font-size: 30px; color: #98b8b4; margin-bottom: 8px; }
}
table { width: 100%; border-collapse: collapse; font-size: 13px; }
th, td { text-align: left; padding: 14px 10px; }
th { padding: 11px 10px; font-weight: 500; background: #f6f9fa; color: #566f79; }
td { border-bottom: 1px solid #edf1f2; }
tr:last-child td { border: none; }
td:first-child, th:first-child { padding-left: 22px; }
td:last-child, th:last-child { padding-right: 22px; }
td:nth-child(2) { font-weight: 600; }
td:nth-child(3) { color: $muted; }
.order-state {
  display: inline-flex;
  align-items: center;
  white-space: nowrap;
  gap: 6px;
  background: #eef2f5;
  color: #58717f;
  font-size: 12px;
  line-height: 24px;
  border-radius: 6px;
  padding: 0 9px;
  &::before { content: ''; width: 6px; height: 6px; background: currentColor; border-radius: 50%; }
  &.state-0, &.state-1 { background: #fff4df; color: #a05a06; }
  &.state-2 { background: #ffefed; color: #be433b; }
  &.state-3 { background: #e9f2ff; color: #306bc0; }
  &.state-5 { background: #dff7ef; color: #087a5a; }
}
@media (min-width: 936px) and (max-height: 810px) {
  header { padding: 14px 22px; }
  td { padding-block: 10px; }
}
@media (max-width: 720px) {
  header { padding: 16px; }
  table, tbody { display: block; }
  thead { display: none; }
  tr {
    padding: 14px 16px;
    display: grid;
    grid-template-columns: 1fr auto;
    align-items: center;
    gap: 6px 4px;
    border-top: 1px solid $line;
  }
  tr td:nth-child(n) { border: 0; padding: 0; overflow-wrap: anywhere; }
  td:nth-child(even) { text-align: right; }
}
</style>
