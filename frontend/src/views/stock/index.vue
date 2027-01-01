<template>
  <div class="app-container">
    <header class="page-heading">
      <div>
        <h1>库存管理</h1>
        <p>共 {{ total }} 种在库物料</p>
      </div>
      <div class="page-actions">
        <el-button v-if="$store.getters.can('stock:record')" icon="el-icon-tickets" @click="openRecordBtn">流水记录</el-button>
        <el-button v-if="$store.getters.can('stock:out')" icon="el-icon-top" :disabled="restoring || submitting" @click="openDialog('out')">出库</el-button>
        <el-button v-if="$store.getters.can('stock:in')" type="primary" icon="el-icon-bottom" :disabled="restoring || submitting" @click="openDialog('in')">入库</el-button>
      </div>
    </header>
    <div v-if="pending && !dialogVisible && $store.getters.can('stock:' + pending.type)" class="pending-stock">
      <span>上次{{ pending.type === 'in' ? '入库' : '出库' }}结果待核实，物料 {{ pending.form.goodsId }}，数量 {{ pending.form.quantity }}。</span>
      <el-button type="text" :disabled="submitting" @click="resume">重试原操作</el-button>
    </div>
    <section class="data-panel">
      <div class="table-tools">
        <el-input v-model="keyword" placeholder="搜索物料名称或 ID" clearable prefix-icon="el-icon-search" @clear="reset" @keyup.enter.native="handleCurrentChange(1)" />
        <el-button type="primary" @click="handleCurrentChange(1)">搜索</el-button>
        <el-button @click="reset">重置</el-button>
      </div>
      <el-table v-loading="loading" class="record-list" :data="tableData">
        <el-table-column class-name="field-id" label="物料 ID" prop="goodsId" min-width="102" />
        <el-table-column class-name="field-title" label="物料名称" min-width="160">
          <template slot-scope="{ row }"><strong>{{ row.goodsName || '未知物料' }}</strong></template>
        </el-table-column>
        <el-table-column class-name="field-qty" label="当前库存" min-width="112">
          <template slot-scope="{ row }">
            <strong :class="{ low: row.quantity < row.warnNum }">{{ row.quantity }}</strong>
          </template>
        </el-table-column>
        <el-table-column class-name="field-warn" label="安全库存" prop="warnNum" min-width="110" />
        <el-table-column label="预警状态" min-width="126">
          <template slot-scope="scope">
            <el-tag v-if="scope.row.quantity < scope.row.warnNum" size="small" type="danger">库存预警</el-tag>
            <el-tag v-else size="small" type="success">正常</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="$store.getters.can('stock:record')" class-name="field-actions" label="操作" width="120">
          <template slot-scope="{ row }">
            <el-button type="text" @click="viewRecords(row.goodsId)">查看流水</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        background
        :total="total"
        :current-page="pageNum"
        :page-size="pageSize"
        :page-sizes="[5,10,20,50]"
        layout="total, sizes, prev, pager, next, jumper"
        @current-change="handleCurrentChange"
        @size-change="handleSizeChange"
      />
    </section>

    <el-dialog
      :title="dialogTitle"
      :visible.sync="dialogVisible"
      :show-close="!submitting"
      :close-on-click-modal="false"
      :close-on-press-escape="!submitting"
      width="400px"
    >
      <el-alert v-if="retrying && !submitting" title="重试将沿用原单号。要修改内容，请先核实流水后另开新操作。" type="info" :closable="false" />
      <el-form :model="form" :disabled="submitting || retrying" label-position="top">
        <el-form-item label="物料ID">
          <el-input v-model.trim="form.goodsId" inputmode="numeric" maxlength="19" />
        </el-form-item>
        <el-form-item label="数量">
          <el-input-number
            v-model="form.quantity"
            :min="1"
            :max="2147483647"
            :precision="0"
            controls-position="right"
            style="width:100%"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" maxlength="500" />
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button :disabled="submitting" @click="dialogVisible = false">关闭</el-button>
        <el-button type="primary" :loading="submitting" :disabled="submitting" @click="submit">{{ retrying && !submitting ? '重试原操作' : '确定' }}</el-button>
      </div>
    </el-dialog>

    <!-- 流水：先输入物料ID弹窗 -->
    <el-dialog title="查询物料流水" :visible.sync="recordInputDialog" width="420px">
      <el-form label-position="top">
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
    <el-dialog title="出入库流水记录" :visible.sync="recordDialogVisible" width="920px">
      <el-table class="record-list" :data="recordList" max-height="360">
        <el-table-column class-name="field-record" label="记录 ID" prop="id" min-width="106" />
        <el-table-column class-name="field-id" label="物料 ID" prop="goodsId" min-width="100" />
        <el-table-column label="类型" width="96">
          <template slot-scope="{ row }">
            <el-tag size="small" :type="Number(row.type) === 1 ? 'success' : 'warning'">{{ Number(row.type) === 1 ? '入库' : '出库' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column class-name="field-number" label="数量" prop="num" width="80" />
        <el-table-column class-name="field-before" label="库存变化" min-width="122">
          <template slot-scope="{ row }">{{ row.stockBefore }} → {{ row.stockAfter }}</template>
        </el-table-column>
        <el-table-column class-name="field-note" label="备注" prop="remark" min-width="125" show-overflow-tooltip />
        <el-table-column class-name="field-time" label="操作时间" prop="createTime" min-width="183" />
      </el-table>
      <div slot="footer">
        <el-button @click="recordDialogVisible = false">关闭</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { getStockList, stockIn, stockOut, getStockRecord } from '@/api/stock'

function hex(bytes) {
  return Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('')
}

export default {
  name: 'StockIndex',
  data() {
    return {
      loading: false,
      submitting: false,
      restoring: true,
      storageKey: '',
      pending: null,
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
  computed: {
    retrying() {
      return !!this.pending && this.pending.form.requestId === this.form.requestId
    }
  },
  created() {
    this.loadList()
    this.restorePending()
  },
  methods: {
    async restorePending() {
      // 同标签页刷新后恢复原请求，登录令牌本身不写入存储。
      try {
        if (!window.crypto.subtle) return
        const bytes = Uint8Array.from(this.$store.getters.token, c => c.charCodeAt(0))
        const digest = await window.crypto.subtle.digest('SHA-256', bytes)
        this.storageKey = 'warehouse.stock.' + hex(new Uint8Array(digest))
        const saved = JSON.parse(window.sessionStorage.getItem(this.storageKey))
        if (saved && ['in', 'out'].includes(saved.type) && saved.form && saved.form.requestId) this.pending = saved
      } catch (_) {
        // 存储不可用时仍可在当前页面重试。
      } finally {
        this.restoring = false
      }
    },
    remember(pending) {
      this.pending = pending
      if (!this.storageKey) return
      try {
        if (pending) window.sessionStorage.setItem(this.storageKey, JSON.stringify(pending))
        else window.sessionStorage.removeItem(this.storageKey)
      } catch (_) {
        // 禁用浏览器存储不应打断已提交操作的处理。
      }
    },
    async loadList() {
      this.loading = true
      try {
        const params = {
          pageNum: this.pageNum,
          pageSize: this.pageSize,
          keyword: this.keyword
        }
        const res = await getStockList(params)
        this.tableData = res.data.records
        this.total = Number(res.data.total || 0)
      } catch (error) {
        // 请求拦截器已提示错误，保留上次成功加载的列表。
      } finally {
        this.loading = false
      }
    },
    // 打开流水输入弹窗
    viewRecords(id) {
      this.queryGoodsId = id
      this.doQueryRecord()
    },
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
    async openDialog(type) {
      if (this.restoring || this.submitting || this.dialogVisible) return
      if (this.pending) {
        try {
          await this.$confirm('上次操作可能已成功。请先核对库存流水，继续会使用新单号并再次变更库存。', '确认新操作', {
            confirmButtonText: '发起新操作', cancelButtonText: '返回', type: 'warning'
          })
        } catch (_) {
          return
        }
      }
      this.dialogType = type
      this.dialogTitle = type === 'in' ? '入库' : '出库'
      this.form = {
        requestId: hex(window.crypto.getRandomValues(new Uint8Array(16))),
        goodsId: '',
        quantity: '',
        remark: ''
      }
      this.dialogVisible = true
    },
    resume() {
      if (!this.pending || this.submitting || this.dialogVisible) return
      this.dialogType = this.pending.type
      this.dialogTitle = this.dialogType === 'in' ? '重试入库' : '重试出库'
      this.form = { ...this.pending.form }
      this.dialogVisible = true
    },
    async submit() {
      if (this.submitting || !this.dialogVisible || !this.form.requestId) return
      const { goodsId, quantity } = this.form
      if (!/^[1-9]\d{0,18}$/.test(goodsId) || (String(goodsId).length === 19 && String(goodsId) > '9223372036854775807') ||
          !Number.isInteger(quantity) || quantity <= 0 || quantity > 2147483647) {
        this.$message.warning('请输入有效物料ID和正整数数量')
        return
      }
      const operation = this.retrying ? this.pending : { type: this.dialogType, form: { ...this.form }}
      this.submitting = true
      this.remember(operation)
      try {
        const send = operation.type === 'in' ? stockIn : stockOut
        await send(operation.form)
        this.remember(null)
        this.form.requestId = ''
        this.dialogVisible = false
        this.$message.success('操作成功')
        this.loadList()
      } catch (_) {
        // 业务错误由请求拦截器提示。未收到成功响应时保留完整快照。
      } finally {
        this.submitting = false
      }
    }
  }
}
</script>

<style scoped lang="scss">
.low { color: #c43c35; }
.pending-stock {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  margin-bottom: 14px;
  padding: 8px 16px;
  background: #fff6e6;
  color: #81551a;
  border-radius: 8px;
}
</style>
