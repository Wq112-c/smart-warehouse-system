<template>
  <div class="dashboard-container">
    <div class="dashboard-head">
      <div>
        <h2>{{ greeting }}，{{ userName }}</h2>
        <p>今天是 {{ today }}，以下为系统实时统计</p>
      </div>
      <el-tag type="success" effect="plain">实时统计</el-tag>
    </div>

    <el-row :gutter="16" class="stat-row">
      <el-col
        v-for="item in statCards"
        :key="item.key"
        :xs="24"
        :sm="12"
        :md="8"
        :lg="6"
      >
        <div class="stat-card">
          <div class="stat-icon" :style="{ color: item.color, background: item.color + '1a' }">
            <i :class="item.icon" />
          </div>
          <div class="stat-info">
            <span>{{ item.label }}</span>
            <strong>{{ stat[item.key] || 0 }}</strong>
          </div>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script>
import { getHomeStatistics } from '@/api/home'

export default {
  name: 'Dashboard',
  data() {
    return {
      stat: {
        materialCount: 0,
        supplierCount: 0,
        orderCount: 0,
        stockWarnCount: 0,
        todayOrderCount: 0,
        finishOrderCount: 0,
        waitPurchaseCount: 0
      }
    }
  },
  computed: {
    userName() {
      return this.$store.getters.name || '管理员'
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
        year: 'numeric',
        month: 'long',
        day: 'numeric',
        weekday: 'long'
      })
    },
    statCards() {
      return [
        { key: 'materialCount', label: '物料总数', icon: 'el-icon-box', color: '#2f54eb' },
        { key: 'supplierCount', label: '供应商总数', icon: 'el-icon-s-cooperation', color: '#13c2c2' },
        { key: 'orderCount', label: '全部订单', icon: 'el-icon-document', color: '#fa8c16' },
        { key: 'stockWarnCount', label: '库存预警', icon: 'el-icon-warning-outline', color: '#f5222d' },
        { key: 'todayOrderCount', label: '今日新增订单', icon: 'el-icon-date', color: '#722ed1' },
        { key: 'finishOrderCount', label: '已完成订单', icon: 'el-icon-circle-check', color: '#52c41a' },
        { key: 'waitPurchaseCount', label: '待采购单', icon: 'el-icon-shopping-cart-2', color: '#eb2f96' }
      ]
    }
  },
  mounted() {
    if (this.$store.getters.can('home:statistics') && this.$store.getters.can('order:listAll')) this.loadStat()
  },
  methods: {
    async loadStat() {
      const res = await getHomeStatistics()
      if (res.code === 1) {
        this.stat = res.data
      }
    }
  }
}
</script>

<style scoped>
.dashboard-container {
  padding: 20px;
}

.dashboard-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 20px;
}

.dashboard-head h2 {
  margin: 0 0 6px;
  font-size: 22px;
  color: #1f2d3d;
}

.dashboard-head p {
  margin: 0;
  color: #8a94a6;
  font-size: 13px;
}

.stat-row {
  margin: 0 -8px;
}

.stat-card {
  background: #fff;
  border: 1px solid #eef1f6;
  border-radius: 8px;
  padding: 20px;
  margin-bottom: 16px;
  display: flex;
  align-items: center;
}

.stat-icon {
  width: 48px;
  height: 48px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
  margin-right: 14px;
}

.stat-info {
  display: flex;
  flex-direction: column;
}

.stat-info span {
  color: #6b778c;
  font-size: 13px;
  margin-bottom: 4px;
}

.stat-info strong {
  color: #1f2d3d;
  font-size: 26px;
  line-height: 1.2;
}
</style>
