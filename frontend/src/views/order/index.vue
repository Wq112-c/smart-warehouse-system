<template>
  <div class="app-container">
    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column label="订单号" prop="orderNumber" />
      <el-table-column label="总金额" prop="totalAmount" />
      <el-table-column label="订单状态">
        <template slot-scope="scope">
          <el-tag :type="statusType(scope.row.status)">{{ statusText(scope.row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" prop="createTime" />
      <el-table-column label="操作" :width="$store.getters.management ? 300 : 115">
        <template slot-scope="scope">
          <!--全部状态都可以查看详情-->
          <el-button size="mini" @click="openDetail(scope.row)">查看详情</el-button>
          <!-- status=1：已付款待审核入库 → 显示审核入库，改为双等号兼容字符串数字 -->
          <el-button v-if="$store.getters.can('stock:in') && scope.row.status == 1" size="mini" type="success" @click="auditPass(scope.row.id)">审核入库</el-button>
          <!-- status=3：入库完成 → 显示审核出库 -->
          <el-button v-if="$store.getters.can('stock:out') && scope.row.status == 3" size="mini" type="warning" @click="auditOut(scope.row.id)">审核出库</el-button>
        </template>
      </el-table-column>
    </el-table>
    <!--修复分页全角横线bug-->
    <el-pagination
      style="margin-top:20px;text-align:right"
      :total="total"
      :current-page="page"
      :page-size="pageSize"
      :page-sizes="[10, 20, 50]"
      layout="total, sizes, prev, pager, next"
      @size-change="handleSizeChange"
      @current-change="loadList"
    />
    <!--订单详情弹窗-->
    <el-dialog title="订单详情" :visible.sync="detailDialogVisible" width="65%">
      <div v-if="orderInfo">
        <p>订单号：{{ orderInfo.orderNumber }}</p>
        <p>收货人：{{ orderInfo.consignee }}</p>
        <p>手机号：{{ orderInfo.phone }}</p>
        <p>收货地址：{{ orderInfo.address }}</p>
        <p>备注：{{ orderInfo.remark }}</p>
        <h4>物料明细清单</h4>
        <el-table :data="orderInfo.itemList" border>
          <el-table-column prop="materialName" label="物料名称" />
          <el-table-column prop="num" label="采购数量" />
          <el-table-column prop="price" label="单价" />
        </el-table>
      </div>
      <span slot="footer">
        <el-button @click="detailDialogVisible=false">关闭</el-button>
      </span>
    </el-dialog>
  </div>
</template>
<script>
// 修复导入名字：去掉Api后缀，和order.js导出保持一致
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
      const res = await getOrderPage({ page: this.page, pageSize: this.pageSize })
      this.tableData = res.data.records
      this.total = Number(res.data.total || 0)
      this.loading = false
    },
    handleSizeChange(size) {
      this.pageSize = size
      this.page = 1
      this.loadList(1)
    },
    async openDetail(row) {
      const res = await getOrderById(row.id)
      this.orderInfo = res.data
      this.detailDialogVisible = true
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
<style scoped>
.app-container{
  padding:20px;
  background:#fff;
}
</style>
