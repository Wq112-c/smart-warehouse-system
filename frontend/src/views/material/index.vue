<template>
  <div class="app-container">
    <!-- 搜索区域 -->
    <div class="search-area">
      <el-input v-model="keyword" placeholder="输入物料名称搜索" style="width:300px" clearable />
      <el-button type="primary" @click="loadList">搜索</el-button>
      <el-button @click="resetSearch">重置</el-button>
      <el-button
        v-if="$store.getters.can('logistics:delete')"
        type="danger"
        :disabled="!multipleIds.length"
        style="float:right;margin-right:10px"
        @click="handleBatchDelete"
      >批量删除</el-button>
      <el-button v-if="$store.getters.can('logistics:add')" type="success" style="float:right" @click="openAddDialog">新增物料</el-button>
    </div>
    <!-- 表格 -->
    <el-table v-loading="loading" :data="tableData" border stripe @selection-change="handleSelectionChange">
      <el-table-column v-if="$store.getters.can('logistics:delete')" type="selection" width="55" />
      <el-table-column label="物料ID" prop="id" />
      <el-table-column label="物料名称" prop="materialName" />
      <el-table-column label="分类ID" prop="categoryId" />
      <el-table-column label="规格" prop="spec" />
      <el-table-column label="单位" prop="unit" />
      <el-table-column label="单价" prop="unitPrice" />
      <el-table-column label="安全库存" prop="safeQty" />
      <el-table-column label="状态">
        <template slot-scope="scope">
          <el-tag :type="scope.row.status === 1 ? 'success' : 'danger'">
            {{ scope.row.status === 1 ? '启用' : '禁用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="备注" prop="remark" />
      <el-table-column label="创建时间" prop="createTime" />
      <el-table-column v-if="$store.getters.can('logistics:update') || $store.getters.can('logistics:delete')" label="操作" width="180">
        <template slot-scope="scope">
          <el-button v-if="$store.getters.can('logistics:update')" size="mini" type="primary" @click="openEditDialog(scope.row)">编辑</el-button>
          <el-button v-if="$store.getters.can('logistics:delete')" size="mini" type="danger" @click="handleDelete(scope.row.id)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <!-- 分页 -->
    <el-pagination
      :current-page="pageNum"
      :page-sizes="[5,10,20]"
      :page-size="pageSize"
      layout="total, sizes, prev, pager, next, jumper"
      :total="total"
      @size-change="handleSizeChange"
      @current-change="handleCurrentChange"
    />
    <!-- 新增/编辑弹窗 -->
    <el-dialog :title="dialogTitle" :visible.sync="dialogVisible" width="550px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="物料名称">
          <el-input v-model="form.materialName" placeholder="请输入物料名称" />
        </el-form-item>
        <el-form-item label="分类ID">
          <el-input-number
            v-model="form.categoryId"
            :min="0"
            :precision="0"
            :step="1"
            controls-position="right"
            style="width:100%"
          />
        </el-form-item>
        <el-form-item label="规格">
          <el-input v-model="form.spec" placeholder="请输入规格" />
        </el-form-item>
        <el-form-item label="单位">
          <el-input v-model="form.unit" placeholder="请输入单位" />
        </el-form-item>
        <el-form-item label="单价">
          <el-input-number
            v-model="form.unitPrice"
            :min="0"
            :precision="2"
            :step="0.01"
            controls-position="right"
            style="width:100%"
          />
        </el-form-item>
        <el-form-item label="安全库存">
          <el-input-number
            v-model="form.safeQty"
            :min="0"
            :precision="0"
            :step="1"
            controls-position="right"
            style="width:100%"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" placeholder="请选择状态">
            <el-option label="禁用" :value="0" />
            <el-option label="启用" :value="1" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" rows="2" placeholder="备注" />
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submitForm">确定</el-button>
      </div>
    </el-dialog>
  </div>
</template>
<script>
import { getMaterialPage, addMaterial, updateMaterial, deleteMaterial } from '@/api/material'
export default {
  name: 'Material',
  data() {
    return {
      loading: false,
      tableData: [],
      keyword: '',
      pageNum: 1,
      pageSize: 10,
      total: 0,
      // 弹窗
      dialogVisible: false,
      dialogTitle: '',
      form: {
        id: null,
        materialName: '',
        categoryId: null,
        spec: '',
        unit: '',
        unitPrice: null,
        safeQty: null,
        status: null,
        remark: ''
      },
      multipleIds: []
    }
  },
  created() {
    this.loadList()
  },
  methods: {
    // 加载列表
    async loadList() {
      this.loading = true
      const res = await getMaterialPage({
        pageNum: this.pageNum,
        pageSize: this.pageSize,
        keyword: this.keyword
      })
      this.tableData = res.data.records
      this.total = Number(res.data.total || 0)
      this.loading = false
    },
    // 重置搜索
    resetSearch() {
      this.keyword = ''
      this.pageNum = 1
      this.loadList()
    },
    // 分页
    handleSizeChange(val) {
      this.pageSize = val
      this.loadList()
    },
    handleCurrentChange(val) {
      this.pageNum = val
      this.loadList()
    },
    // 多选
    handleSelectionChange(rows) {
      this.multipleIds = rows.map(item => item.id)
    },
    // 新增
    openAddDialog() {
      this.dialogTitle = '新增物料'
      this.form = {
        id: null,
        materialName: '',
        categoryId: null,
        spec: '',
        unit: '',
        unitPrice: null,
        safeQty: null,
        status: null,
        remark: ''
      }
      this.dialogVisible = true
    },
    // 编辑
    openEditDialog(row) {
      this.dialogTitle = '编辑物料'
      this.form = { ...row }
      this.dialogVisible = true
    },
    // 提交
    async submitForm() {
      if (this.form.id) {
        await updateMaterial(this.form)
      } else {
        await addMaterial(this.form)
      }
      this.dialogVisible = false
      this.loadList()
      this.$message.success('操作成功')
    },
    // 删除单条
    handleDelete(id) {
      this.$confirm('确定删除？', '提示', {
        type: 'warning'
      }).then(async() => {
        await deleteMaterial([id])
        this.loadList()
        this.$message.success('删除成功')
      })
    },
    // 批量删除
    handleBatchDelete() {
      if (!this.multipleIds.length) {
        this.$message.warning('请先选择要删除的物料')
        return
      }
      this.$confirm(`确定删除选中的 ${this.multipleIds.length} 条物料？`, '提示', {
        type: 'warning'
      }).then(async() => {
        await deleteMaterial(this.multipleIds)
        this.multipleIds = []
        this.loadList()
        this.$message.success('删除成功')
      })
    }
  }
}
</script>
<style scoped>
.search-area {
  margin-bottom:15px;
}
</style>
