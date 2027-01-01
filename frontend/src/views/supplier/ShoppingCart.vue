<template>
  <el-dialog
    title="采购购物车"
    :visible.sync="visible"
    width="min(920px, 95%)"
    :show-close="!busy"
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
  >
    <div class="cart-tools cart-header">
      <label for="cart-supplier">结算供应商</label>
      <el-select id="cart-supplier" v-model="supplierId" filterable placeholder="请选择供应商" :disabled="busy">
        <el-option v-for="item in suppliers" :key="item.id" :label="item.supplierName" :value="item.id" />
      </el-select>
      <span>购物车按账号保存，所选物料将向该供应商采购。</span>
    </div>
    <el-table
      v-if="visible"
      v-loading="busy"
      class="record-list with-selection"
      :data="items"
      max-height="400"
      empty-text="购物车为空，请在供应商列表中选择物料加入"
      @selection-change="selected = $event"
    >
      <el-table-column type="selection" width="46" />
      <el-table-column class-name="field-title" label="物料名称" min-width="130">
        <template slot-scope="{ row }">
          {{ row.materialName || '物料已失效，请移除' }}
        </template>
      </el-table-column>
      <el-table-column class-name="field-spec" label="规格" prop="spec" min-width="90" />
      <el-table-column class-name="field-unit" label="单位" prop="unit" width="72" />
      <el-table-column class-name="field-price" label="单价（元）" prop="price" align="right" width="118" />
      <el-table-column class-name="field-number" label="采购数量" width="168" align="center">
        <template slot-scope="{ row }">
          <el-input-number
            v-model="row.num"
            size="mini"
            :min="1"
            :max="Math.max(9999, row.num || 0)"
            :precision="0"
            :disabled="busy || !row.materialName"
            @change="(num, previous) => changeNum(row, num, previous)"
          />
        </template>
      </el-table-column>
      <el-table-column class-name="field-amount" label="小计（元）" align="right" min-width="118">
        <template slot-scope="{ row }">{{ (subtotal(row) / 100).toFixed(2) }}</template>
      </el-table-column>
      <el-table-column class-name="field-actions" label="操作" width="82" align="center">
        <template slot-scope="{ row }">
          <el-button type="text" class="remove" :disabled="busy" @click="remove(row)">移除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div slot="footer" class="cart-tools">
      <el-button :disabled="busy || !selected.length" type="danger" plain @click="remove()">批量移除</el-button>
      <span class="summary">已选 {{ selected.length }} 种，合计 <strong>¥{{ total }}</strong></span>
      <el-button :disabled="busy" @click="visible = false">关闭</el-button>
      <el-button v-if="allowOrder" type="primary" :disabled="busy || !selected.length || !supplierId" @click="checkout">创建订单</el-button>
    </div>
  </el-dialog>
</template>

<script>
import { getCart, updateCartNum, removeCartItem, removeCartItems } from '@/api/shoppingCart'
import { submitOrder } from './orderIntent'

export default {
  name: 'ShoppingCart',
  props: {
    allowOrder: { type: Boolean, required: true },
    suppliers: { type: Array, required: true }
  },
  data() {
    return {
      visible: false,
      busy: false,
      supplierId: null,
      items: [],
      selected: []
    }
  },
  computed: {
    total() {
      const cents = this.selected.reduce((sum, row) => sum + this.subtotal(row), 0)
      return (cents / 100).toFixed(2)
    }
  },
  methods: {
    subtotal(row) {
      return Math.round(row.price * 100) * row.num
    },
    async open(supplierId) {
      if (this.busy) return
      this.supplierId = this.suppliers.some(item => item.id === supplierId) ? supplierId : null
      this.items = []
      this.selected = []
      this.visible = true
      this.busy = true
      try {
        await this.loadItems()
      } catch (err) {
        this.visible = false
      } finally {
        this.busy = false
      }
    },
    async loadItems() {
      const res = await getCart()
      this.selected = []
      this.items = res.data || []
    },
    async changeNum(row, num, previous) {
      if (this.busy || !Number.isInteger(num) || num < 1 || num > 9999) {
        await this.$nextTick()
        this.$set(row, 'num', previous)
        return
      }
      this.busy = true
      try {
        const version = row.version
        if (!Number.isInteger(version) || version < 0) throw new Error('购物车版本无效')
        const res = await updateCartNum(row.id, num, version)
        // 丢失响应版本时重新读库，不能猜测下一个版本或重放旧数量。
        if (res.data !== version + 1) throw new Error('购物车版本未同步')
        this.$set(row, 'version', res.data)
      } catch (err) {
        // 冲突或网络超时都不能重放旧数量。请求拦截器已提示错误，重新读取并清空旧勾选。
        this.$set(row, 'num', previous)
        try {
          await this.loadItems()
          this.$message.info('购物车已刷新，请核对最新数量并重新勾选')
        } catch (_) {
          this.visible = false
          this.$message.warning('未能刷新购物车，请重新打开后再修改')
        }
      } finally {
        this.busy = false
      }
    },
    async remove(row) {
      if (this.busy) return
      const ids = row ? [row.id] : this.selected.map(item => item.id)
      if (!ids.length) return
      try {
        await this.$confirm(`确认从购物车移除 ${ids.length} 种物料？`, '移除物料', { type: 'warning' })
      } catch (err) {
        return
      }
      this.busy = true
      try {
        if (row) {
          await removeCartItem(row.id)
        } else {
          await removeCartItems(ids)
        }
        this.items = this.items.filter(item => !ids.includes(item.id))
        this.$message.success('已移除')
      } catch (err) {
        // 请求拦截器已提示错误，保留原列表。
      } finally {
        this.busy = false
      }
    },
    async checkout() {
      if (!this.visible || !this.allowOrder || this.busy || !this.supplierId || !this.selected.length) return
      if (this.selected.some(row => !row.materialName || !Number.isInteger(row.num) || row.num < 1 || row.num > 9999)) {
        return this.$message.warning('请确认物料有效，数量在 1 到 9999 之间')
      }
      const goodsList = this.selected.map(row => ({
        cartId: row.id,
        goodsId: row.materialId,
        num: row.num,
        price: row.price
      }))
      this.busy = true
      try {
        // 勾选行由创建订单事务按归属、物料和数量清理，重试时不再另发删除请求。
        const order = await submitOrder({ supplierId: this.supplierId, remark: '购物车采购', goodsList }, this.$confirm)
        if (!order) return
        this.visible = false
        this.$emit('ordered', order.data)
      } catch (err) {
        // 即使服务器已清理购物车，也可用原请求取回订单编号。
        this.$emit('unconfirmed')
      } finally {
        this.busy = false
      }
    }
  }
}
</script>

<style scoped lang="scss">
@import '~@/styles/variables';

.cart-tools {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}
.cart-header {
  margin-bottom: 18px;
  padding: 15px;
  border-radius: 10px;
  background: #f3f8f8;
  label { font-weight: 600; color: $ink; }
  span { font-size: 13px; color: $muted; line-height: 1.6; }
}
.summary {
  margin-left: auto;
  color: $muted;
  strong { font-size: 21px; color: $brand; margin-left: 5px; }
}
.remove { color: #cc4545; }
@media (max-width: 700px) {
  .cart-header .el-select { width: 100%; }
  .cart-tools .summary { width: 100%; order: -1; text-align: right; }
  .cart-tools .el-button { padding-inline: 11px; }
}
</style>
