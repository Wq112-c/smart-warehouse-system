package com.sky.controller.admin;

import com.sky.cache.HomeStatisticsCache;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.sky.dto.MaterialDTO;
import com.sky.dto.UpdateMaterialDTO;
import com.sky.entity.Material;
import com.sky.mapper.MaterialMapper;
import com.sky.result.Result;
import com.sky.service.MaterialService;
//import io.swagger.annotations.Api;
//import io.swagger.annotations.ApiOperation;
import com.sky.vo.MaterialVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/admin/material")
//@Api(tags = "物料相关接口")
@Slf4j
public class MaterialController {
    @Autowired
    private HomeStatisticsCache homeStatisticsCache;


    @Autowired
    private MaterialService materialService;

    @Autowired
    private MaterialMapper materialMapper;

    @Autowired
    private RedisTemplate<String,Object> redisTemplate;

    @PostMapping
//    @ApiOperation("新增物料")
    @SaCheckPermission("logistics:add")
    public Result save(@RequestBody MaterialDTO logisticsDTO)
    {
        log.info("新增物料{}",logisticsDTO);
        materialService.saveLogistics(logisticsDTO);
        return Result.success("新增物料成功");
    }

    @PutMapping
//    @ApiOperation("修改物料")
    @SaCheckPermission("logistics:update")
    public Result update(@RequestBody UpdateMaterialDTO updateMaterialDTO){
        log.info("修改物料{}",updateMaterialDTO);
        materialService.update(updateMaterialDTO);
        return Result.success("修改物料成功");
    }

    @DeleteMapping
//    @ApiOperation("删除物料")
    @SaCheckPermission("logistics:delete")
    public Result delete(@RequestParam List<Long> ids){
        log.info("删除物料：{}",ids);
        boolean success = materialService.removeByIds(ids);
        if (success) {
            // 删除成功才清理缓存
            homeStatisticsCache.invalidate();
            Set<String> keys = redisTemplate.keys("material:page:*");
            if(keys != null && !keys.isEmpty()){
                redisTemplate.delete(keys);
            }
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
    ){
        String key = "material:page:" + pageNum + ":" + pageSize + ":" + keyword;
        IPage<MaterialVO> cachePage = (IPage<MaterialVO>) redisTemplate.opsForValue().get(key);
        if(cachePage != null){
            return Result.success(cachePage);
        }

        IPage<Material> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<Material> wrapper = Wrappers.lambdaQuery();
        if (keyword != null && !keyword.isEmpty()) {
            wrapper.like(Material::getMaterialName, keyword);
        }
        IPage<Material> materialPage = materialMapper.selectPage(page, wrapper);

        // 不要用 new Page<> 去转VO！
        List<MaterialVO> voList = materialPage.getRecords().stream()
                .map(material -> {
                    MaterialVO vo = new MaterialVO();
                    BeanUtils.copyProperties(material, vo);
                    return vo;
                }).collect(Collectors.toList());

        // 自己组装分页VO，不用MyBatis的Page对象存入Redis
        Page<MaterialVO> voPage = new Page<>();
        voPage.setCurrent(pageNum);
        voPage.setSize(pageSize);
        voPage.setTotal(materialPage.getTotal());
        voPage.setRecords(voList);


        return Result.success(voPage);
    }

}
