package com.sky.service.impl;

import com.sky.cache.HomeStatisticsCache;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sky.dto.MaterialDTO;
import com.sky.dto.UpdateMaterialDTO;
import com.sky.entity.Material;
import com.sky.mapper.MaterialMapper;
import com.sky.service.MaterialService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


import java.time.LocalDateTime;
import java.util.Set;

@Service
@Slf4j
public class MaterialServiceImpl extends ServiceImpl<MaterialMapper, Material>
        implements MaterialService {
    @Autowired
    private HomeStatisticsCache homeStatisticsCache;

    @Autowired
    private MaterialMapper materialMapper;
    @Autowired
    private RedisTemplate<String,Object> redisTemplate;
    @Override
    public void saveLogistics(MaterialDTO materialDTO) {//新增
        Material material=new Material();
        BeanUtils.copyProperties(materialDTO, material);
        material.setCreateTime(LocalDateTime.now());
        material.setUpdateTime(LocalDateTime.now());
        material.setCreateUser(Long.valueOf(StpUtil.getLoginIdAsLong()));
        material.setUpdateUser(Long.valueOf(StpUtil.getLoginIdAsLong()));

        materialMapper.insert(material);

        // 删除首页统计缓存
        homeStatisticsCache.invalidate();
// 删除全部物料分页缓存（包含所有keyword的）
        Set<String> keys = redisTemplate.keys("material:page:*");
        if(keys != null && !keys.isEmpty()){
            redisTemplate.delete(keys);
        }
    }


    @Override
    public void update(UpdateMaterialDTO updateMaterialDTO) {
        Material Material=new Material();
        BeanUtils.copyProperties(updateMaterialDTO,Material);

        Material.setUpdateTime(LocalDateTime.now());
        Material.setUpdateUser(Long.valueOf(StpUtil.getLoginIdAsLong()));

        materialMapper.updateById(Material);
        // 删除首页统计缓存
        homeStatisticsCache.invalidate();
// 删除全部物料分页缓存（包含所有keyword的）
        Set<String> keys = redisTemplate.keys("material:page:*");
        if(keys != null && !keys.isEmpty()){
            redisTemplate.delete(keys);
        }
    }


}
