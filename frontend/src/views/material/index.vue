<template>
  <div class="app-container">
    <header class="page-heading">
      <div>
        <h1>{{ $store.getters.management ? '物料管理' : '物料目录' }}</h1>
        <p>共 {{ total }} 种物料</p>
      </div>
      <div v-if="$store.getters.can('logistics:delete') || $store.getters.can('logistics:add')" class="page-actions">
        <el-button v-if="$store.getters.can('logistics:delete')" type="danger" plain :disabled="!multipleIds.length" icon="el-icon-delete" @click="handleBatchDelete">批量删除</el-button>
        <el-button v-if="$store.getters.can('logistics:add')" type="primary" icon="el-icon-plus" @click="openAddDialog">新增物料</el-button>
      </div>
    </header>
    <section class="data-panel">
      <div class="table-tools">
        <el-input v-model="keyword" placeholder="搜索物料名称" clearable prefix-icon="el-icon-search" @clear="resetSearch" @keyup.enter.native="handleCurrentChange(1)" />
        <el-button type="primary" @click="handleCurrentChange(1)">搜索</el-button>
        <el-button @click="resetSearch">重置</el-button>
      </div>
      <el-table v-loading="loading" class="record-list" :class="{ 'with-selection': $store.getters.can('logistics:delete') }" :data="tableData" @selection-change="handleSelectionChange">
        <el-table-column v-if="$store.getters.can('logistics:delete')" type="selection" width="50" />
        <el-table-column class-name="field-title" label="物料名称" min-width="175">
          <template slot-scope="{ row }">
            <strong>{{ row.materialName }}</strong>
            <small class="material-id">ID {{ row.id }} · 分类 {{ row.categoryId == null ? '—' : row.categoryId }}</small>
          </template>
        </el-table-column>
        <el-table-column class-name="field-spec" label="规格" prop="spec" min-width="110" show-overflow-tooltip />
        <el-table-column class-name="field-unit" label="单位" prop="unit" width="68" />
        <el-table-column class-name="field-price" label="单价（元）" prop="unitPrice" width="114" align="right" />
        <el-table-column class-name="field-warn" label="安全库存" prop="safeQty" width="100" align="right" />
        <el-table-column label="状态" width="100" align="center">
          <template slot-scope="scope">
            <el-tag size="small" :type="scope.row.status === 1 ? 'success' : 'danger'">
              {{ scope.row.status === 1 ? '启用' : '禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column class-name="field-note" label="备注" prop="remark" min-width="98" show-overflow-tooltip />
        <el-table-column class-name="field-time" label="创建时间" min-width="180">
          <template slot-scope="{ row }">{{ (row.createTime || '').replace('T', ' ') }}</template>
        </el-table-column>
        <el-table-column v-if="$store.getters.can('logistics:update') || $store.getters.can('logistics:delete')" class-name="field-actions" label="操作" width="128">
          <template slot-scope="scope">
            <el-button v-if="$store.getters.can('logistics:update')" type="text" @click="openEditDialog(scope.row)">编辑</el-button>
            <el-button v-if="$store.getters.can('logistics:delete')" type="text" class="danger-link" @click="handleDelete(scope.row.id)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        background
        :current-page="pageNum"
        :page-sizes="[5,10,20]"
        :page-size="pageSize"
        layout="total, sizes, prev, pager, next, jumper"
        :total="total"
        @size-change="handleSizeChange"
        @current-change="handleCurrentChange"
      />
    </section>

    <el-dialog :title="dialogTitle" :visible.sync="dialogVisible" width="620px" top="6vh">
      <el-form :model="form" label-position="top" class="material-form">
        <el-form-item label="物料名称" class="full-row">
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
        <el-form-item label="备注" class="full-row">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="备注" />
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
      try {
        const res = await getMaterialPage({
          pageNum: this.pageNum,
          pageSize: this.pageSize,
          keyword: this.keyword
        })
        this.tableData = res.data.records
        this.total = Number(res.data.total || 0)
      } catch (error) {
        // 请求拦截器已提示错误，保留上次成功加载的列表。
      } finally {
        this.loading = false
      }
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
      this.pageNum = 1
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

<style scoped lang="scss">
.material-id { display: block; color: #677c85; font-size: 12px; }
.material-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px 20px;
  .el-form-item { margin: 0; }
  .full-row { grid-column: 1 / -1; }
  .el-select { width: 100%; }
  @media (max-width: 450px) { grid-template-columns: minmax(0, 1fr); }
}
</style>
