<template>
  <div class="app-container">
    <header class="page-heading">
      <div>
        <h1>{{ $store.getters.management ? '供应商管理' : '供应商选购' }}</h1>
        <p>共 {{ total }} 家供应商</p>
      </div>
      <div class="page-actions supplier-actions">
        <el-button v-if="$store.getters.can('cart:manage')" icon="el-icon-shopping-cart-2" :type="$store.getters.can('supplier:add') ? 'default' : 'primary'" :disabled="retrying" @click="$refs.cart.open(cartSupplierId)">查看购物车</el-button>
        <el-button v-if="$store.getters.can('supplier:add')" type="primary" icon="el-icon-plus" @click="openAddDialog">新增供应商</el-button>
      </div>
    </header>
    <div v-if="pending && $store.getters.can('userorder:add')" class="pending-order">
      <span>上次{{ pending.goodsList[0].cartId ? '购物车' : '直接' }}下单未确认，共 {{ pending.goodsList.length }} 项。重试会沿用原请求。</span>
      <div>
        <el-button type="text" :disabled="retrying" @click="discardPending">放弃重试</el-button>
        <el-button type="primary" size="small" :loading="retrying" @click="retryOrder">重试原请求</el-button>
      </div>
    </div>
    <div v-if="currentOrderId && !payDialogVisible" class="pending-order">
      订单 {{ currentOrderId }} 已创建
      <el-button type="text" :disabled="orderLoading" @click="openPayment(currentOrderId)">继续确认下单</el-button>
    </div>
    <section class="data-panel">
      <div class="table-tools">
        <el-input v-model="searchName" placeholder="搜索供应商名称" prefix-icon="el-icon-search" clearable @clear="handleSearch" @keyup.enter.native="handleSearch" />
        <el-button type="primary" @click="handleSearch">搜索</el-button>
        <el-select v-if="$store.getters.can('cart:manage')" v-model="cartSupplierId" clearable filterable placeholder="选择购物车结算供应商" class="supplier-choice">
          <el-option
            v-for="item in supplierAllOptions"
            :key="item.id"
            :label="item.supplierName"
            :value="item.id"
          />
        </el-select>
      </div>
      <el-table v-loading="loading" class="record-list" :data="tableData">
        <el-table-column type="index" class-name="field-index" label="序号" width="72" :index="(page - 1) * pageSize + 1" />
        <el-table-column class-name="field-title" label="供应商名称" min-width="220">
          <template slot-scope="{ row }">
            <span class="company"><i class="el-icon-office-building" /><strong>{{ row.supplierName }}</strong></span>
          </template>
        </el-table-column>
        <el-table-column prop="contactPerson" class-name="field-contact" label="联系人" width="120" />
        <el-table-column prop="phone" label="手机号" width="150" />
        <el-table-column prop="address" class-name="field-address" label="地址" min-width="200" />
        <el-table-column class-name="field-actions" label="操作" :width="$store.getters.management ? 234 : 112">
          <template slot-scope="{ row }">
            <el-button v-if="$store.getters.can('logistics:query')" type="primary" size="mini" plain icon="el-icon-shopping-bag-2" :disabled="retrying" @click="handleSelect(row)">选购</el-button>
            <el-button v-if="$store.getters.can('supplier:update')" type="text" @click="handleEdit(row)">编辑</el-button>
            <el-button v-if="$store.getters.can('supplier:delete')" type="text" class="danger-link" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        background
        layout="total, prev, pager, next"
        :total="total"
        :current-page="page"
        :page-size="pageSize"
        @current-change="handlePageChange"
      />
    </section>
    <el-dialog :title="form.id ? '修改供应商' : '新增供应商'" :visible.sync="dialogVisible" width="500px">
      <el-form :model="form" label-position="top">
        <el-form-item label="供应商名称">
          <el-input v-model="form.supplierName" placeholder="请输入供应商名称" />
        </el-form-item>
        <el-form-item label="联系人">
          <el-input v-model="form.contactPerson" placeholder="请输入联系人" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" placeholder="请输入手机号" />
        </el-form-item>
        <el-form-item label="地址">
          <el-input v-model="form.address" placeholder="请输入地址" />
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submitForm">保存</el-button>
      </div>
    </el-dialog>
    <!-- 物料选择弹窗 -->
    <el-dialog
      title="选购物料"
      :visible.sync="materialDialogVisible"
      width="min(1020px, 95%)"
      :show-close="!materialLoading"
      :close-on-click-modal="false"
      :close-on-press-escape="!materialLoading"
    >
      <div class="purchase-bar">
        <strong>{{ currentSupplier ? currentSupplier.supplierName : '' }}</strong>
        <span>已选 {{ selectedMaterials.length }} 种物料</span>
      </div>
      <el-table v-loading="materialLoading" class="record-list with-selection" :data="materialList" max-height="380" @selection-change="handleSelectionChange">
        <el-table-column type="selection" width="55" :selectable="canPurchase" />
        <el-table-column prop="materialName" class-name="field-title" label="物料名称" min-width="136" />
        <el-table-column prop="spec" class-name="field-spec" label="规格" min-width="96" />
        <el-table-column prop="unit" class-name="field-unit" label="单位" />
        <el-table-column class-name="field-number" label="采购数量" width="168">
          <template slot-scope="scope">
            <el-input-number v-model="scope.row.buyNum" :min="1" :max="9999" :precision="0" size="mini" />
          </template>
        </el-table-column>
        <el-table-column prop="unitPrice" class-name="field-price" label="参考单价" min-width="110" />
        <el-table-column prop="safeQty" class-name="field-warn" label="安全库存" min-width="102" />
        <el-table-column prop="remark" class-name="field-note" label="备注" min-width="96" show-overflow-tooltip />
        <el-table-column v-if="$store.getters.can('cart:manage')" class-name="field-actions" label="操作" width="154" align="center">
          <template slot-scope="{ row }">
            <el-button v-if="canPurchase(row)" type="primary" plain size="mini" icon="el-icon-shopping-cart-2" @click="addMaterialToCart(row)">加入购物车</el-button>
            <span v-else>{{ row.status === 1 ? '未设置单价' : '已禁用' }}</span>
          </template>
        </el-table-column>
      </el-table>
      <div slot="footer" class="dialog-footer">
        <el-button :disabled="materialLoading" @click="materialDialogVisible = false">关闭</el-button>
        <el-button v-if="$store.getters.can('cart:manage')" :disabled="materialLoading" icon="el-icon-shopping-cart-2" @click="openCart">查看购物车</el-button>
        <el-button v-if="$store.getters.can('userorder:add')" type="primary" :disabled="materialLoading || !selectedMaterials.length" @click="submitPurchaseOrder">勾选项直接下单</el-button>
      </div>
    </el-dialog>
    <shopping-cart ref="cart" :allow-order="$store.getters.can('userorder:add')" :suppliers="supplierAllOptions" @ordered="openPayment" @unconfirmed="restorePending" />
    <el-dialog
      title="确认下单"
      :visible.sync="payDialogVisible"
      width="min(680px, 95%)"
      :show-close="!paying"
      :close-on-click-modal="false"
      :close-on-press-escape="!paying"
      append-to-body
    >
      <div v-loading="orderLoading">
        <template v-if="orderInfo">
          <div class="order-summary">
            <span>订单号：{{ orderInfo.orderNumber }}</span>
            <strong>合计 ¥{{ Number(orderInfo.totalAmount).toFixed(2) }}</strong>
          </div>
          <el-table class="record-list" :data="orderInfo.itemList" max-height="300">
            <el-table-column prop="materialName" class-name="field-title" label="物料名称" min-width="140" />
            <el-table-column prop="num" class-name="field-number" label="数量" width="80" align="right" />
            <el-table-column prop="price" class-name="field-price" label="单价（元）" min-width="114" align="right" />
            <el-table-column prop="subtotal" class-name="field-amount" label="小计（元）" min-width="114" align="right" />
          </el-table>
        </template>
        <p v-else-if="!orderLoading">
          订单 {{ currentOrderId }} 已创建，暂时无法读取明细。
          <el-button type="text" @click="loadOrderDetail">重新加载</el-button>
        </p>
        <p class="payment-note">确认后将模拟支付并进入待入库状态，不会实际扣款。</p>
      </div>
      <div slot="footer">
        <el-button :disabled="paying" @click="payDialogVisible = false">暂不确认</el-button>
        <el-button type="primary" :loading="paying" :disabled="orderLoading || !orderInfo" @click="handlePayConfirm">确认下单</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import { addSupplier, getSupplierList, deleteSupplier, updateSupplier, getSupplierById, getSupplierAll } from '@/api/supplier'
import { getMaterialPage } from '@/api/material'
import { addToCart } from '@/api/shoppingCart'
import ShoppingCart from './ShoppingCart.vue'
import { getOrderById, orderOut } from '@/api/order'
import { submitOrder, pendingOrder, forgetOrder } from './orderIntent'
export default {
  name: 'SupplierIndex',
  components: { ShoppingCart },
  data() {
    return {
      tableData: [],
      loading: false,
      searchName: '',
      total: 0,
      page: 1,
      pageSize: 10,
      dialogVisible: false,
      form: {
        id: null,
        supplierName: '',
        contactPerson: '',
        phone: '',
        address: '',
        status: 1
      },
      materialDialogVisible: false,
      materialLoading: false,
      materialList: [],
      selectedMaterials: [],
      currentSupplier: null,
      payDialogVisible: false,
      currentOrderId: null,
      orderInfo: null,
      orderLoading: false,
      paying: false,
      pending: null,
      retrying: false,

      // 购物车结算供应商
      cartSupplierId: null,
      supplierAllOptions: []
    }
  },
  created() {
    this.restorePending()
    this.getList()
    if (this.$store.getters.can('cart:manage')) {
      this.loadSupplierAll()
      if (this.$route.query.cart === '1') this.$nextTick(() => this.$refs.cart.open(null))
    }
  },
  methods: {
    // 加载全部供应商（调用Redis缓存接口 /supplier/listAll）
    loadSupplierAll() {
      getSupplierAll().then(res => {
        this.supplierAllOptions = res.data
      })
    },

    getList() {
      this.loading = true
      const params = {
        page: this.page,
        pageSize: this.pageSize,
        supplierName: this.searchName
      }
      getSupplierList(params).then(res => {
        this.tableData = res.data.records || []
        this.total = Number(res.data.total || 0)
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    handleSearch() {
      this.page = 1
      this.getList()
    },
    handlePageChange(newPage) {
      this.page = newPage
      this.getList()
    },
    openAddDialog() {
      this.form = { id: null, supplierName: '', contactPerson: '', phone: '', address: '', status: 1 }
      this.dialogVisible = true
    },
    handleEdit(row) {
      getSupplierById(row.id).then(res => {
        this.form = res.data
        this.dialogVisible = true
      }).catch(() => {
        this.$message.error('获取详情失败')
      })
    },
    submitForm() {
      if (!this.form.supplierName) {
        return this.$message.warning('供应商名称不能为空')
      }
      let req
      if (this.form.id) {
        req = updateSupplier(this.form)
      } else {
        req = addSupplier(this.form)
      }
      req.then(() => {
        this.$message.success('操作成功')
        this.dialogVisible = false
        this.getList()
        // 新增/修改完，重新加载下拉缓存数据
        this.loadSupplierAll()
      }).catch(() => {
        this.$message.error('操作失败')
      })
    },
    handleDelete(row) {
      this.$confirm('确认删除该供应商？', '警告', { type: 'warning' }).then(() => {
        deleteSupplier(row.id).then(() => {
          this.$message.success('删除成功')
          this.getList()
          // 删除后刷新下拉
          this.loadSupplierAll()
        }).catch(() => {
          this.$message.error('删除失败')
        })
      }).catch(() => {})
    },
    canPurchase(row) {
      return row.status === 1 && row.unitPrice != null && row.unitPrice >= 0
    },
    async addMaterialToCart(row) {
      if (this.materialLoading || !this.canPurchase(row)) return
      if (!Number.isInteger(row.buyNum) || row.buyNum < 1 || row.buyNum > 9999) {
        return this.$message.warning('请输入 1 到 9999 之间的整数')
      }
      this.materialLoading = true
      try {
        await addToCart(row.id, row.buyNum)
        this.$message.success(`${row.materialName} × ${row.buyNum} 已加入购物车`)
      } catch (err) {
        // 请求失败时保留输入数量，错误由请求拦截器提示。
      } finally {
        this.materialLoading = false
      }
    },
    openCart() {
      this.materialDialogVisible = false
      this.$refs.cart.open(this.currentSupplier.id)
    },
    handleSelect(row) {
      this.materialList = []
      this.selectedMaterials = []
      this.currentSupplier = row
      this.materialDialogVisible = true
      this.materialLoading = true
      getMaterialPage({ pageNum: 1, pageSize: 100 }).then(res => {
        const records = res.data.records || []
        this.materialList = records.map(item => {
          return { ...item, buyNum: 1 }
        })
        this.materialLoading = false
      }).catch(() => {
        this.$message.error('获取物料列表失败')
        this.materialLoading = false
      })
    },
    handleSelectionChange(val) {
      this.selectedMaterials = val
    },
    async submitPurchaseOrder() {
      if (!this.materialDialogVisible || this.materialLoading) return
      if (this.selectedMaterials.length === 0) {
        return this.$message.warning('请至少勾选一种物料')
      }
      if (this.selectedMaterials.some(row => !Number.isInteger(row.buyNum) || row.buyNum < 1 || row.buyNum > 9999)) {
        return this.$message.warning('请输入 1 到 9999 之间的整数')
      }
      const orderData = {
        supplierId: this.currentSupplier.id,
        remark: '向供应商发起采购',
        goodsList: this.selectedMaterials.map(selectedItem => {
          const realRow = this.materialList.find(m => m.id === selectedItem.id)
          return {
            goodsId: selectedItem.id,
            num: realRow ? realRow.buyNum : 1,
            price: selectedItem.unitPrice ? selectedItem.unitPrice : 0
          }
        })
      }
      try {
        this.materialLoading = true
        const res = await submitOrder(orderData, this.$confirm)
        if (!res) return
        this.materialDialogVisible = false
        this.openPayment(res.data)
      } catch (err) {
        await this.restorePending()
      } finally {
        this.materialLoading = false
      }
    },
    async restorePending() {
      this.pending = await pendingOrder()
    },
    async retryOrder() {
      if (this.retrying || !this.pending) return
      this.retrying = true
      try {
        const res = await submitOrder(this.pending, this.$confirm)
        if (res) this.openPayment(res.data)
      } catch (_) {
        this.$message.warning('下单结果尚未确认，已保留原请求')
      } finally {
        await this.restorePending()
        this.retrying = false
      }
    },
    async discardPending() {
      const id = this.pending.requestId
      try {
        await this.$confirm('放弃重试不会撤销已生成的订单。请先核实订单列表，下次提交将创建新订单。', '放弃重试', { type: 'warning' })
        forgetOrder(id)
        await this.restorePending()
      } catch (_) {
        // 取消时保留原请求。
      }
    },
    openPayment(orderId) {
      this.pending = null
      this.currentOrderId = orderId
      this.orderInfo = null
      this.payDialogVisible = true
      return this.loadOrderDetail()
    },
    async loadOrderDetail() {
      const id = this.currentOrderId
      this.orderLoading = true
      try {
        const res = await getOrderById(id)
        if (id !== this.currentOrderId) return
        this.orderInfo = res.data
        if (Number(res.data.status) !== 0) {
          this.payDialogVisible = false
          this.currentOrderId = null
          this.orderLoading = false
          this.$message.warning('该订单已不在待付款状态，请在订单管理中查看')
        }
      } catch (err) {
        // 创建订单与查询明细的权限不同，保留已创建的订单 ID。
        if (id === this.currentOrderId) this.orderInfo = null
      } finally {
        if (id === this.currentOrderId) this.orderLoading = false
      }
    },
    async handlePayConfirm() {
      if (!this.payDialogVisible || !this.currentOrderId || !this.orderInfo || this.orderLoading || this.paying) return
      this.paying = true
      try {
        await orderOut(this.currentOrderId)
        this.$message.success('下单成功，等待审核入库')
        this.payDialogVisible = false
        this.currentOrderId = null
      } catch (e) {
        this.$message.warning('订单已创建，请核实支付状态，勿重复创建订单')
      } finally {
        this.paying = false
      }
    }
  }
}
</script>

<style scoped lang="scss">
@import '~@/styles/variables';

.supplier-choice { margin-left: auto; }
.company {
  display: flex;
  align-items: center;
  gap: 10px;
  i { background: #ebf7f3; color: $brand; font-size: 17px; padding: 9px; border-radius: 9px; }
  strong { color: $ink; font-weight: 600; }
}
.pending-order, .purchase-bar {
  background: #eaf7f3;
  border-radius: 8px;
  display: flex;
  padding: 12px 16px;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  margin-bottom: 16px;
  color: #096d60;
}
.payment-note { color: $muted; margin-top: 16px; line-height: 1.6; }
</style>
