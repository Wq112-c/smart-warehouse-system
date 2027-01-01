<template>
  <div class="app-container dashboard">
    <header class="page-heading">
      <div>
        <h1>{{ greeting }}，{{ $store.getters.name || '管理员' }}</h1>
        <p>{{ today }}</p>
      </div>
      <el-button v-if="showStats || showOrders" icon="el-icon-refresh" :loading="loading" @click="refresh">刷新数据</el-button>
    </header>

    <el-alert v-if="failed" title="仓储统计暂时无法加载，请稍后刷新" type="warning" show-icon :closable="false" />
    <div v-if="showStats && !failed" v-loading="loading" class="metrics">
      <div v-for="card in cards" :key="card.key" class="data-panel metric" :class="card.theme">
        <div class="metric-label">{{ card.label }} <i :class="card.icon" /></div>
        <strong>{{ count(card.key) }}</strong>
        <div v-if="card.key === 'orderCount'" class="today">今日新增 <b>{{ count('todayOrderCount') }}</b></div>
        <router-link v-else-if="can(card.permission)" :to="card.path">{{ card.action }} <i class="el-icon-right" /></router-link>
      </div>
    </div>

    <div class="summary" :class="{ split: showStats && !failed && showOrders }">
      <recent-orders v-if="showOrders" ref="recent" />
      <section v-if="showStats && !failed" class="data-panel progress">
        <h2>订单完成情况</h2>
        <div class="ring">
          <svg viewBox="0 0 120 120" aria-hidden="true">
            <circle cx="60" cy="60" r="52" />
            <circle class="arc" cx="60" cy="60" r="52" pathLength="100" :stroke-dasharray="(rate || 0) + ' 100'" transform="rotate(-90 60 60)" />
          </svg>
          <div>
            <strong>{{ rate === null ? '—' : rate + '%' }}</strong>
            <span>完成率</span>
          </div>
        </div>
        <dl>
          <div><dt>已完成订单</dt><dd>{{ count('finishOrderCount') }}</dd></div>
          <div><dt>待审核采购单</dt><dd>{{ count('waitPurchaseCount') }}</dd></div>
        </dl>
      </section>
    </div>
    <h2 v-if="hasShortcuts" class="links-title">快捷入口</h2>
    <workspace-links />
  </div>
</template>

<script>
import { getHomeStatistics } from '@/api/home'
import RecentOrders from '@/components/RecentOrders'
import WorkspaceLinks from '@/components/WorkspaceLinks'

export default {
  name: 'Dashboard',
  components: { RecentOrders, WorkspaceLinks },
  data() {
    return {
      stat: {},
      failed: false,
      loading: false,
      cards: [
        { key: 'orderCount', label: '全部订单', icon: 'el-icon-document', theme: 'primary' },
        { key: 'materialCount', label: '物料总数', icon: 'el-icon-box', theme: 'material', permission: 'logistics:query', path: '/material/index', action: '查看物料' },
        { key: 'supplierCount', label: '供应商总数', icon: 'el-icon-truck', theme: 'supplier', permission: 'supplier:query', path: '/supplier/index', action: '查看供应商' },
        { key: 'stockWarnCount', label: '库存预警', icon: 'el-icon-warning-outline', theme: 'warning', permission: 'stock:query', path: '/stock/index', action: '查看库存' }
      ]
    }
  },
  computed: {
    can() { return this.$store.getters.can },
    showStats() { return this.can('home:statistics') && this.can('order:listAll') },
    showOrders() { return this.can('userorder:query') },
    hasShortcuts() {
      return this.showOrders || this.can('ai:chat') || this.cards.some(item => item.permission && this.can(item.permission))
    },
    rate() {
      const total = Number(this.stat.orderCount)
      const finished = Number(this.stat.finishOrderCount)
      if (!total || !Number.isFinite(finished) || finished > total) return null
      return Math.round(finished / total * 1000) / 10
    },
    greeting() {
      const hour = new Date().getHours()
      if (hour < 6) return '凌晨好'
      if (hour < 12) return '上午好'
      if (hour < 18) return '下午好'
      return '晚上好'
    },
    today() {
      return new Date().toLocaleDateString('zh-CN', {
        year: 'numeric', month: 'long', day: 'numeric', weekday: 'long'
      })
    }
  },
  created() {
    if (this.showStats) this.loadStat()
  },
  methods: {
    count(key) {
      return this.stat[key] == null ? '—' : Number(this.stat[key]).toLocaleString('zh-CN')
    },
    refresh() {
      if (this.showStats) this.loadStat()
      if (this.showOrders) this.$refs.recent.load()
    },
    async loadStat() {
      this.loading = true
      try {
        const res = await getHomeStatistics()
        this.stat = res.data
        this.failed = false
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

h1 { overflow-wrap: anywhere; }
h2 { font-size: 17px; }
.metrics, .summary { display: grid; gap: 18px; margin-bottom: 20px; }
.metrics { grid-template-columns: repeat(4, minmax(0, 1fr)); }
.metric {
  display: flex;
  flex-direction: column;
  padding: 17px 21px 18px;
  .metric-label {
    display: flex;
    justify-content: space-between;
    align-items: center;
    font-weight: 500;
    i { border-radius: 11px; font-size: 21px; padding: 9px; background: #e3f6f1; color: $brand; }
  }
  strong { font-size: 31px; line-height: 1.25; font-weight: 650; margin: 5px 0 12px; overflow-wrap: anywhere; }
  a, .today { margin-top: auto; font-size: 13px; color: $muted; }
  a { align-self: flex-start; }
  a:hover { color: $brand; }
  &.primary {
    position: relative;
    isolation: isolate;
    overflow: hidden;
    border-color: transparent;
    background: linear-gradient(115deg, #076458, #0c9482);
    color: white;
    i { color: white; background: #ffffff22; }
    .today { color: #def8f2; }
    b { margin-left: 4px; }
    &::after {
      content: '';
      position: absolute;
      inset: 0;
      background: repeating-radial-gradient(circle at 105% 125%, transparent 0 9px, #ffffff1c 10px 11px);
      mask-image: linear-gradient(115deg, transparent 38%, black);
      z-index: -1;
    }
  }
  &.supplier .metric-label i { background: #e8f1ff; color: #4578c9; }
  &.warning .metric-label i { background: #fff2da; color: #c97907; }
}
.summary { grid-template-columns: minmax(0, 1fr); }
.summary.split { grid-template-columns: minmax(0, 2.2fr) minmax(254px, 1fr); }
.progress {
  padding: 19px 22px;
  display: flex;
  flex-direction: column;
  .ring {
    margin: auto;
    position: relative;
    width: 178px;
    height: 178px;
    display: grid;
    place-items: center;
    text-align: center;
    svg { position: absolute; inset: 0; width: 100%; height: 100%; fill: none; stroke: #edf3f3; stroke-width: 11px; }
    .arc { stroke: #109b84; transition: stroke-dasharray .6s ease; }
    strong, span { display: block; }
    strong { font-size: 27px; font-weight: 650; }
    span { color: $muted; font-size: 13px; }
  }
  dl { margin: 0; }
  dl div { display: flex; justify-content: space-between; align-items: center; padding-top: 10px; }
  dt { color: #506971; font-size: 13px; }
  dt::before { content: ''; display: inline-block; width: 8px; height: 8px; margin-right: 9px; border-radius: 50%; background: #109b84; }
  dl div + div dt::before { background: #eca73d; }
  dd { margin: 0; font-size: 16px; font-weight: 600; }
}
.links-title { margin: 24px 0 12px; }
.el-alert { margin-bottom: 16px; }
@media (min-width: 936px) and (max-height: 810px) {
  .page-heading, .metrics, .summary { margin-bottom: 14px; }
  .metric strong { margin: 0 0 4px; }
  .metric { padding-block: 12px; }
  .links-title { margin: 12px 0 8px; }
}
@media (max-width: 1250px) {
  .metric { padding: 15px; }
  .metrics, .summary { gap: 12px; }
}
@media (max-width: 1170px) and (min-width: 992px), (max-width: 935px) {
  .summary.split { grid-template-columns: minmax(0, 1fr); }
  .progress { flex-direction: row; align-items: center; gap: 14px; flex-wrap: wrap; }
  .progress .ring { width: 132px; height: 132px; }
  .progress .ring strong { font-size: 22px; }
  .progress dl { flex: 1; min-width: 130px; }
}
@media (max-width: 740px) {
  .metrics { grid-template-columns: 1fr 1fr; }
  .metric {
    padding: 12px 14px;
    .metric-label { font-size: 13px; }
    .metric-label i { font-size: 17px; padding: 6px; }
    strong { font-size: 25px; margin: 4px 0 8px; }
  }
  .progress { padding: 16px; }
  .progress h2 { width: 100%; }
  .dashboard .page-heading { gap: 8px; }
}
</style>
