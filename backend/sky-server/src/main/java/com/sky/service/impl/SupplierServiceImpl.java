package com.sky.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.type.TypeReference;
import com.sky.cache.CatalogCache;
import com.sky.dto.SupplierDTO;
import com.sky.entity.Supplier;
import com.sky.exception.BaseException;
import com.sky.mapper.CacheInvalidationMapper.Scope;
import com.sky.mapper.SupplierMapper;
import com.sky.service.SupplierService;
import com.sky.vo.SupplierVO;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class SupplierServiceImpl extends ServiceImpl<SupplierMapper, Supplier> implements SupplierService {
    @Autowired
    private CatalogCache cache;

    @Override
    public SupplierVO getById(Long id) {
        return cache.getOrLoad(Scope.SUPPLIER, "info:" + id, 600, new TypeReference<SupplierVO>() {}, () -> {
            Supplier supplier = baseMapper.selectById(id);
            if (supplier == null) return null;
            SupplierVO vo = new SupplierVO();
            BeanUtils.copyProperties(supplier, vo);
            return vo;
        });
    }

    @Override
    public List<Supplier> listAllSupplier() {
        return cache.getOrLoad(Scope.SUPPLIER, "all", 1800, new TypeReference<List<Supplier>>() {},
                () -> baseMapper.selectList(null));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveSupplier(SupplierDTO supplierDTO) {
        Supplier supplier = new Supplier();
        BeanUtils.copyProperties(supplierDTO, supplier);
        LocalDateTime now = LocalDateTime.now();
        long userId = StpUtil.getLoginIdAsLong();
        supplier.setCreateTime(now);
        supplier.setUpdateTime(now);
        supplier.setCreateUser(userId);
        supplier.setUpdateUser(userId);
        if (!save(supplier)) throw new BaseException("新增供应商失败");
        cache.invalidate(Scope.SUPPLIER);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(SupplierDTO supplierDTO) {
        Supplier supplier = new Supplier();
        BeanUtils.copyProperties(supplierDTO, supplier);
        supplier.setUpdateTime(LocalDateTime.now());
        supplier.setUpdateUser(StpUtil.getLoginIdAsLong());
        if (!updateById(supplier)) throw new BaseException("供应商不存在或更新失败");
        cache.invalidate(Scope.SUPPLIER);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(List<Long> ids) {
        if (!removeByIds(ids)) throw new BaseException("供应商不存在或删除失败");
        cache.invalidate(Scope.SUPPLIER);
    }
}
