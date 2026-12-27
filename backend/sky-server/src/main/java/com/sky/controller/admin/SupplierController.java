package com.sky.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.sky.dto.SupplierDTO;
import com.sky.entity.Supplier;
import com.sky.mapper.SupplierMapper;
import com.sky.result.Result;
import com.sky.service.SupplierService;
import com.sky.vo.SupplierVO;
//import io.swagger.annotations.Api;
//import io.swagger.annotations.ApiModelProperty;
//import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/admin/supplier")
//@Api(tags = "供应商相关接口")
@Slf4j
public class SupplierController {
    @Autowired
    private SupplierMapper supplierMapper;

    @Autowired
    private SupplierService supplierService;
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    private static final String SUPPLIER_ONE_KEY = "supplier:info:";
    // 新增
    @SaCheckPermission("supplier:add")
    @PostMapping
//    @SaCheckPermission("supplier:add")
    public Result save(@RequestBody SupplierDTO supplierDTO){
        supplierService.saveSupplier(supplierDTO);
        // 新增 → 清空下拉列表缓存
        supplierService.clearSupplierAllCache();
        return Result.success();
    }
    @PutMapping
    @SaCheckPermission("supplier:update")
//    @SaCheckPermission("supplier:edit")
    public Result<String> update(@RequestBody SupplierDTO supplierDTO){
        supplierService.update(supplierDTO);
        // 修改：清下拉 + 这条详情缓存
        supplierService.clearSupplierAllCache();
        supplierService.clearSupplierInfoCache(supplierDTO.getId());
        return Result.success();
    }
    @DeleteMapping
    @SaCheckPermission("supplier:delete")
//    @SaCheckPermission("supplier:delete")
    public Result delete(@RequestParam("ids") List<Long> ids){
        supplierService.delete(ids);
        // 批量删除：清除下拉缓存
        supplierService.clearSupplierAllCache();
        // 循环删掉每一个被删除供应商的详情缓存
        for (Long id : ids) {
            supplierService.clearSupplierInfoCache(id);
        }
        return Result.success();
    }
    @GetMapping("/{id}")
    @SaCheckPermission("supplier:query")
//    @SaCheckPermission("supplier:query")
    public Result<SupplierVO> getById(@PathVariable Long id) {
        String key = SUPPLIER_ONE_KEY + id;
        SupplierVO cacheVo = (SupplierVO) redisTemplate.opsForValue().get(key);
        if (cacheVo != null) {
            return Result.success(cacheVo);
        }
        Supplier supplier = supplierMapper.selectById(id);
        if (supplier == null) {
            return Result.error("供应商不存在");
        }
        SupplierVO vo = new SupplierVO();
        BeanUtils.copyProperties(supplier, vo);
        redisTemplate.opsForValue().set(key, vo, 600, TimeUnit.SECONDS);
        return Result.success(vo);
    }

    // 分页查询接口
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
