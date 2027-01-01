<template>
  <div class="app-container">
    <header class="page-heading">
      <div>
        <h1>{{ $store.getters.management ? '订单管理' : '我的订单' }}</h1>
        <p>共 {{ total }} 笔订单</p>
      </div>
      <el-button icon="el-icon-refresh" :loading="loading" @click="loadList(page)">刷新列表</el-button>
    </header>
    <section class="data-panel">
      <el-table v-loading="loading" class="record-list" :data="tableData">
        <el-table-column class-name="field-title" label="订单号" prop="orderNumber" min-width="190" />
        <el-table-column label="订单金额" min-width="128">
          <template slot-scope="{ row }"><strong>¥{{ Number(row.totalAmount).toFixed(2) }}</strong></template>
        </el-table-column>
        <el-table-column label="订单状态" min-width="134">
          <template slot-scope="scope">
            <el-tag size="small" :type="statusType(scope.row.status)">{{ statusText(scope.row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column class-name="field-time" label="创建时间" min-width="186">
          <template slot-scope="{ row }">{{ (row.createTime || '').replace('T', ' ') }}</template>
        </el-table-column>
        <el-table-column class-name="field-actions" label="操作" :width="$store.getters.management ? 214 : 115">
          <template slot-scope="scope">
            <el-button
              type="text"
              :loading="detailLoadingId === scope.row.id"
              :disabled="detailLoadingId !== null"
              @click="openDetail(scope.row)"
            >查看详情</el-button>
            <el-button v-if="$store.getters.can('stock:in') && scope.row.status == 1" size="mini" type="primary" plain @click="auditPass(scope.row.id)">审核入库</el-button>
            <el-button v-if="$store.getters.can('stock:out') && scope.row.status == 3" size="mini" type="warning" plain @click="auditOut(scope.row.id)">审核出库</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        background
        :total="total"
        :current-page="page"
        :page-size="pageSize"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @size-change="handleSizeChange"
        @current-change="loadList"
      />
    </section>

    <el-dialog title="订单详情" :visible.sync="detailDialogVisible" width="750px">
      <div v-if="orderInfo">
        <div class="order-summary">
          <span>订单号 {{ orderInfo.orderNumber }}</span>
          <strong>合计 ¥{{ Number(orderInfo.totalAmount).toFixed(2) }}</strong>
        </div>
        <div class="delivery">
          <p>收货人 {{ orderInfo.consignee || '—' }} {{ orderInfo.phone }}</p>
          <p>收货地址 {{ orderInfo.address || '—' }}</p>
          <p v-if="orderInfo.remark">订单备注 {{ orderInfo.remark }}</p>
        </div>
        <el-table class="record-list" :data="orderInfo.itemList" max-height="320">
          <el-table-column prop="materialName" class-name="field-title" label="物料名称" min-width="150" />
          <el-table-column prop="num" class-name="field-number" label="采购数量" width="104" />
          <el-table-column prop="price" class-name="field-price" label="单价（元）" min-width="116" align="right" />
          <el-table-column prop="subtotal" class-name="field-amount" label="小计（元）" min-width="116" align="right" />
        </el-table>
      </div>
      <span slot="footer">
        <el-button @click="detailDialogVisible=false">关闭</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import { getOrderPage, getOrderById, auditPass, auditOut } from '@/api/order'
export default {
  name: 'OrderIndex',
  data() {
    return {
      tableData: [],
      loading: false,
      total: 0,
      page: 1,
      pageSize: 10,
      detailDialogVisible: false,
      detailLoadingId: null,
      orderInfo: null
    }
  },
  created() {
    this.loadList()
  },
  methods: {
    async loadList(pageNum = 1) {
      this.page = pageNum
      this.loading = true
      try {
        const res = await getOrderPage({ page: this.page, pageSize: this.pageSize })
        this.tableData = res.data.records
        this.total = Number(res.data.total || 0)
      } catch (error) {
        // 请求拦截器已提示错误，保留上次成功加载的列表。
      } finally {
        this.loading = false
      }
    },
    handleSizeChange(size) {
      this.pageSize = size
      this.page = 1
      this.loadList(1)
    },
    async openDetail(row) {
      // 两端共用同一个弹窗，加载期间只保留一次详情请求。
      if (this.detailLoadingId !== null || this.detailDialogVisible) return
      this.detailLoadingId = row.id
      this.orderInfo = null
      try {
        const res = await getOrderById(row.id)
        this.orderInfo = res.data
        this.detailDialogVisible = true
      } catch (error) {
        // 请求拦截器已提示错误，允许重新点击。
      } finally {
        this.detailLoadingId = null
      }
    },
    statusText(status) {
      const map = {
        0: '待付款',
        1: '已付款待入库',
        2: '审核驳回',
        3: '入库完成',
        4: '已取消',
        5: '出库完成'
      }
      return map[status] || '未知状态'
    },
    statusType(status) {
      const map = {
        0: 'warning',
        1: 'success',
        2: 'danger',
        3: 'success',
        4: 'info',
        5: 'success'
      }
      return map[status] || 'info'
    },
    // 审核入库
    async auditPass(orderId) {
      try {
        await auditPass(orderId)
        this.$message.success('审核入库成功')
        this.loadList(this.page)
      } catch (err) {
        this.$message.error('审核入库失败')
      }
    },
    // 审核出库
    async auditOut(orderId) {
      try {
        await auditOut(orderId)
        this.$message.success('审核出库成功')
        this.loadList(this.page)
      } catch (err) {
        this.$message.error('审核出库失败')
      }
    }
  }
}
</script>

<style scoped lang="scss">
.delivery { line-height: 2; margin: 16px 0; overflow-wrap: anywhere; }
</style>
