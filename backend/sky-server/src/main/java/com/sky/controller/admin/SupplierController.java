package com.sky.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.sky.dto.SupplierDTO;
import com.sky.entity.Supplier;
import com.sky.result.Result;
import com.sky.service.SupplierService;
import com.sky.vo.SupplierVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin/supplier")
public class SupplierController {
    @Autowired
    private SupplierService supplierService;

    @SaCheckPermission("supplier:add")
    @PostMapping
    public Result save(@RequestBody SupplierDTO supplierDTO) {
        supplierService.saveSupplier(supplierDTO);
        return Result.success();
    }

    @PutMapping
    @SaCheckPermission("supplier:update")
    public Result<String> update(@RequestBody SupplierDTO supplierDTO) {
        supplierService.update(supplierDTO);
        return Result.success();
    }

    @DeleteMapping
    @SaCheckPermission("supplier:delete")
    public Result delete(@RequestParam("ids") List<Long> ids) {
        supplierService.delete(ids);
        return Result.success();
    }

    @GetMapping("/{id}")
    @SaCheckPermission("supplier:query")
    public Result<SupplierVO> getById(@PathVariable Long id) {
        SupplierVO vo = supplierService.getById(id);
        return vo == null ? Result.error("供应商不存在") : Result.success(vo);
    }

    @GetMapping("/page")
    @SaCheckPermission("supplier:query")
//    @SaCheckPermission("supplier:query")
    public Result<Page<Supplier>> page(

            @RequestParam(defaultValue = "1") Integer page,      // 当前页码
            @RequestParam(defaultValue = "10") Integer pageSize,  // 每页条数
            @RequestParam(required = false) String supplierName) { // 搜索名字

        // 1. 创建分页对象
        Page<Supplier> pageInfo = new Page<>(page, pageSize);

        // 2. 构造查询条件
        LambdaQueryWrapper<Supplier> wrapper = new LambdaQueryWrapper<>();
        if (supplierName != null && !supplierName.trim().isEmpty()) {
            wrapper.like(Supplier::getSupplierName, supplierName);
        }
        wrapper.orderByDesc(Supplier::getId); // 按 ID 倒序（最新加的排最前）

        // 3. 调用 Service 的分页查询 (注意：这里调的是 supplierService，不再是 Mapper)
        supplierService.page(pageInfo, wrapper);

//        String test = null;
//        test.length();
        // 4. 返回分页数据
        return Result.success(pageInfo);
    }

    @GetMapping("/listAll")
    @SaCheckPermission("supplier:query")
    public Result<List<Supplier>> listAll() {
        return Result.success(supplierService.listAllSupplier());
    }
}
