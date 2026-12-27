<template>
  <div class="app-container">
    <div style="margin-bottom:15px;display:flex;gap:10px;align-items:center;">
      <el-input v-model="keyword" placeholder="输入物料名称搜索" style="width:240px" />
      <el-button type="primary" @click="loadList">搜索</el-button>
      <el-button @click="reset">重置</el-button>
      <div style="margin-left:auto;">
        <el-button v-if="$store.getters.can('stock:in')" type="primary" @click="openDialog('in')">入库</el-button>
        <el-button v-if="$store.getters.can('stock:out')" type="warning" @click="openDialog('out')">出库</el-button>
        <el-button v-if="$store.getters.can('stock:record')" type="info" @click="openRecordBtn">流水记录</el-button>
      </div>
    </div>
    <el-table
      v-loading="loading"
      :data="tableData"
      border
      stripe
    >
      <el-table-column label="物料ID" prop="goodsId" />
      <el-table-column label="物料名称" prop="goodsName" />
      <el-table-column label="当前库存">
        <template slot-scope="scope">
          <span :style="{color: scope.row.quantity < scope.row.warnNum ? 'red' : '#333'}">
            {{ scope.row.quantity }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="安全库存" prop="warnNum" />
      <el-table-column label="预警状态">
        <template slot-scope="scope">
          <el-tag v-if="scope.row.quantity < scope.row.warnNum" type="danger">库存预警</el-tag>
          <el-tag v-else type="success">正常</el-tag>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination
      style="margin-top:12px;text-align:right;"
      :total="total"
      :current-page="pageNum"
      :page-size="pageSize"
      :page-sizes="[5,10,20,50]"
      layout="total, sizes, prev, pager, next, jumper"
      @current-change="handleCurrentChange"
      @size-change="handleSizeChange"
    />

    <!--出入库弹窗-->
    <el-dialog :title="dialogTitle" :visible.sync="dialogVisible" width="400px">
      <el-form :model="form">
        <el-form-item label="物料ID">
          <el-input-number
            v-model="form.goodsId"
            :min="1"
            :precision="0"
            controls-position="right"
            style="width:100%"
          />
        </el-form-item>
        <el-form-item label="数量">
          <el-input-number
            v-model="form.quantity"
            :min="1"
            :precision="0"
            controls-position="right"
            style="width:100%"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" />
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submit">确定</el-button>
      </div>
    </el-dialog>

    <!-- 流水：先输入物料ID弹窗 -->
    <el-dialog title="查询物料流水" :visible.sync="recordInputDialog" width="420px">
      <el-form>
        <el-form-item label="物料ID">
          <el-input-number
            v-model="queryGoodsId"
            :min="1"
            :precision="0"
            controls-position="right"
            style="width:100%"
          />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button @click="recordInputDialog = false">取消</el-button>
        <el-button type="primary" @click="doQueryRecord">查询</el-button>
      </div>
    </el-dialog>

    <!--流水列表弹窗-->
    <el-dialog title="出入库流水记录" :visible.sync="recordDialogVisible" width="620px">
      <el-table :data="recordList" border stripe max-height="340">
        <el-table-column label="记录ID" prop="id" />
        <el-table-column label="物料ID" prop="goodsId" />
        <el-table-column label="操作类型" prop="type" />
        <el-table-column label="数量" prop="num" />
        <el-table-column label="备注" prop="remark" />
        <el-table-column label="操作时间" prop="createTime" />
      </el-table>
      <div slot="footer">
        <el-button @click="recordDialogVisible = false">关闭</el-button>
      </div>
    </el-dialog>
  </div>
</template>
<script>
import { getStockList, stockIn, stockOut, getStockRecord } from '@/api/stock'
export default {
  name: 'StockIndex',
  data() {
    return {
      loading: false,
      tableData: [],
      total: 0,
      pageNum: 1,
      pageSize: 10,
      keyword: '',
      dialogVisible: false,
      dialogType: 'in',
      dialogTitle: '入库',
      form: {
        goodsId: '',
        quantity: '',
        remark: ''
      },
      // 流水相关
      recordInputDialog: false,
      recordDialogVisible: false,
      recordList: [],
      queryGoodsId: ''
    }
  },
  created() {
    this.loadList()
  },
  methods: {
    async loadList() {
      this.loading = true
      const params = {
        pageNum: this.pageNum,
        pageSize: this.pageSize,
        keyword: this.keyword
      }
      const res = await getStockList(params)
      this.tableData = res.data.records
      this.total = Number(res.data.total || 0)
      this.loading = false
    },
    // 打开流水输入弹窗
    openRecordBtn() {
      this.queryGoodsId = ''
      this.recordInputDialog = true
    },
    // 执行查询流水
    async doQueryRecord() {
      if (!this.queryGoodsId) {
        this.$message.warning('请输入物料ID')
        return
      }
      this.recordInputDialog = false
      const res = await getStockRecord(this.queryGoodsId)
      this.recordList = res.data
      this.recordDialogVisible = true
    },
    handleCurrentChange(val) {
      this.pageNum = val
      this.loadList()
    },
    handleSizeChange(val) {
      this.pageSize = val
      this.pageNum = 1
      this.loadList()
    },
    reset() {
      this.keyword = ''
      this.pageNum = 1
      this.loadList()
    },
    openDialog(type) {
      this.dialogType = type
      this.dialogVisible = true
      this.dialogTitle = type === 'in' ? '入库' : '出库'
      this.form = {
        goodsId: '',
        quantity: '',
        remark: ''
      }
    },
    async submit() {
      if (!this.form.goodsId || !this.form.quantity) {
        this.$message.warning('物料ID和数量不能为空')
        return
      }
      try {
        if (this.dialogType === 'in') {
          await stockIn(this.form)
        } else {
          await stockOut(this.form)
        }
        this.$message.success('操作成功')
        this.dialogVisible = false
        this.loadList()
      } catch (e) {
        this.$message.error('操作失败')
      }
    }
  }
}
</script>
<style scoped>
.app-container {
  padding: 20px;
  background-color: #fff;
}
</style>
