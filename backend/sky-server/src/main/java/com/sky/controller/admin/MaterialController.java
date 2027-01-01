package com.sky.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.sky.dto.MaterialDTO;
import com.sky.dto.UpdateMaterialDTO;
import com.sky.result.Result;
import com.sky.service.MaterialService;
import com.sky.vo.MaterialVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin/material")
@Slf4j
public class MaterialController {
    @Autowired
    private MaterialService materialService;

    @PostMapping
    @SaCheckPermission("logistics:add")
    public Result save(@RequestBody MaterialDTO logisticsDTO)
    {
        log.info("新增物料{}",logisticsDTO);
        materialService.saveLogistics(logisticsDTO);
        return Result.success("新增物料成功");
    }

    @PutMapping
    @SaCheckPermission("logistics:update")
    public Result update(@RequestBody UpdateMaterialDTO updateMaterialDTO){
        log.info("修改物料{}",updateMaterialDTO);
        materialService.update(updateMaterialDTO);
        return Result.success("修改物料成功");
    }

    @DeleteMapping
    @SaCheckPermission("logistics:delete")
    public Result delete(@RequestParam List<Long> ids){
        log.info("删除物料：{}",ids);
        if (materialService.removeByIds(ids)) {
            return Result.success("删除物料成功");
        }
        return Result.error("删除失败");
    }

    @GetMapping("/page")
    @SaCheckPermission("logistics:query")
    public Result<IPage<MaterialVO>> page(
            @RequestParam(defaultValue = "1") Long pageNum,
            @RequestParam(defaultValue = "10") Long pageSize,
            @RequestParam(required = false) String keyword
    ) {
        return Result.success(materialService.pageMaterials(pageNum, pageSize, keyword));
    }
}
