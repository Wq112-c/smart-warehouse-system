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
      :data="items"
      max-height="400"
      border
      empty-text="购物车为空，请在供应商列表中选择物料加入"
      @selection-change="selected = $event"
    >
      <el-table-column type="selection" width="46" />
      <el-table-column label="物料名称" min-width="130">
        <template slot-scope="{ row }">
          {{ row.materialName || '物料已失效，请移除' }}
        </template>
      </el-table-column>
      <el-table-column label="规格" prop="spec" min-width="90" />
      <el-table-column label="单位" prop="unit" width="60" />
      <el-table-column label="单价（元）" prop="price" align="right" width="104" />
      <el-table-column label="采购数量" width="150" align="center">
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
      <el-table-column label="小计（元）" align="right" min-width="106">
        <template slot-scope="{ row }">{{ (subtotal(row) / 100).toFixed(2) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="68" align="center">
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
import { createOrder } from '@/api/order'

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
        const res = await getCart()
        this.items = res.data || []
      } catch (err) {
        this.visible = false
      } finally {
        this.busy = false
      }
    },
    async changeNum(row, num, previous) {
      if (this.busy || !Number.isInteger(num) || num < 1 || num > 9999) {
        await this.$nextTick()
        this.$set(row, 'num', previous)
        return
      }
      this.busy = true
      try {
        await updateCartNum(row.id, num)
      } catch (err) {
        this.$set(row, 'num', previous)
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
      if (!this.allowOrder || this.busy || !this.supplierId || !this.selected.length) return
      if (this.selected.some(row => !row.materialName || !Number.isInteger(row.num) || row.num < 1 || row.num > 9999)) {
        return this.$message.warning('请确认物料有效，数量在 1 到 9999 之间')
      }
      const ids = this.selected.map(row => row.id)
      const goodsList = this.selected.map(row => ({
        goodsId: row.materialId,
        num: row.num,
        price: row.price
      }))
      this.busy = true
      try {
        const order = await createOrder({ supplierId: this.supplierId, remark: '购物车采购', goodsList })
        // 订单已经落库，清理购物车失败也要继续支付，避免重复下单。
        try {
          await removeCartItems(ids)
        } catch (err) {
          this.$message.warning('订单已创建，购物车清理失败，请手动移除已购项，勿重复下单')
        }
        this.visible = false
        this.$emit('ordered', order.data)
      } catch (err) {
        // 下单失败时保留勾选和购物车数据。
      } finally {
        this.busy = false
      }
    }
  }
}
</script>

<style scoped>
.cart-tools {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}
.cart-header {
  margin-bottom: 16px;
}
.cart-tools span {
  color: #606266;
  font-size: 14px;
}
.summary {
  margin-left: auto;
}
.summary strong, .remove {
  color: #d94738;
}
.summary strong {
  font-size: 19px;
}
</style>
