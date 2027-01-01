package com.sky.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.type.TypeReference;
import com.sky.cache.CatalogCache;
import com.sky.dto.MaterialDTO;
import com.sky.dto.UpdateMaterialDTO;
import com.sky.entity.Material;
import com.sky.exception.BaseException;
import com.sky.mapper.CacheInvalidationMapper.Scope;
import com.sky.mapper.MaterialMapper;
import com.sky.service.MaterialService;
import com.sky.vo.MaterialVO;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.stream.Collectors;

@Service
public class MaterialServiceImpl extends ServiceImpl<MaterialMapper, Material> implements MaterialService {
    @Autowired
    private CatalogCache cache;

    @Override
    public IPage<MaterialVO> pageMaterials(Long pageNum, Long pageSize, String keyword) {
        String filter = keyword == null ? "" : keyword;
        String suffix = "page:" + pageNum + ":" + pageSize + ":" + filter;
        return cache.getOrLoad(Scope.MATERIAL, suffix, 300, new TypeReference<Page<MaterialVO>>() {}, () -> {
            LambdaQueryWrapper<Material> wrapper = Wrappers.lambdaQuery();
            if (!filter.isEmpty()) wrapper.like(Material::getMaterialName, filter);
            Page<Material> page = baseMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
            Page<MaterialVO> result = new Page<>(pageNum, pageSize, page.getTotal());
            result.setRecords(page.getRecords().stream().map(material -> {
                MaterialVO vo = new MaterialVO();
                BeanUtils.copyProperties(material, vo);
                return vo;
            }).collect(Collectors.toList()));
            return result;
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveLogistics(MaterialDTO materialDTO) {
        Material material = new Material();
        BeanUtils.copyProperties(materialDTO, material);
        LocalDateTime now = LocalDateTime.now();
        long userId = StpUtil.getLoginIdAsLong();
        material.setCreateTime(now);
        material.setUpdateTime(now);
        material.setCreateUser(userId);
        material.setUpdateUser(userId);
        if (baseMapper.insert(material) != 1) throw new BaseException("新增物料失败");
        cache.invalidate(Scope.MATERIAL);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(UpdateMaterialDTO updateMaterialDTO) {
        Material material = new Material();
        BeanUtils.copyProperties(updateMaterialDTO, material);
        material.setUpdateTime(LocalDateTime.now());
        material.setUpdateUser(StpUtil.getLoginIdAsLong());
        if (baseMapper.updateById(material) != 1) throw new BaseException("物料不存在或更新失败");
        cache.invalidate(Scope.MATERIAL);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean removeByIds(Collection<?> ids) {
        if (ids == null || ids.isEmpty() || baseMapper.deleteBatchIds(ids) == 0) return false;
        cache.invalidate(Scope.MATERIAL);
        return true;
    }
}
