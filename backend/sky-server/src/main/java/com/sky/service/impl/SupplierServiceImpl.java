package com.sky.service.impl;

import com.sky.cache.HomeStatisticsCache;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sky.dto.SupplierDTO;
import com.sky.entity.Supplier;
import com.sky.mapper.SupplierMapper;
import com.sky.result.Result;
import com.sky.service.SupplierService;
import com.sky.vo.SupplierVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class SupplierServiceImpl extends ServiceImpl<SupplierMapper,Supplier> implements SupplierService {
    @Autowired
    private HomeStatisticsCache homeStatisticsCache;

    @Autowired
    private SupplierMapper supplierMapper;
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    private static final String SUPPLIER_ALL_KEY = "supplier:all";
    private static final String SUPPLIER_ONE_KEY = "supplier:info:";


//    @Autowired
//    private SupplierMapper supplierMapper;

    @Override
    public SupplierVO getById(Long id) {
        SupplierVO supplierVO = new SupplierVO();
        Supplier supplier = baseMapper.selectById(id);
        // 加判空！
        if(supplier != null){
            BeanUtils.copyProperties(supplier, supplierVO);
        }
        return supplierVO;
    }

    @Override
    @Transactional
    public void saveSupplier(SupplierDTO supplierDTO) {
     Supplier supplier=new Supplier();
     BeanUtils.copyProperties(supplierDTO, supplier);


        // ↓↓↓ 在这里填充时间和用户
        LocalDateTime now = LocalDateTime.now();
        Long userId = Long.valueOf(StpUtil.getLoginIdAsLong());

        supplier.setCreateTime(now);
        supplier.setUpdateTime(now);
        supplier.setCreateUser(userId);
        supplier.setUpdateUser(userId);

        this.save(supplier);
    }

    //修改
    @Override
    public void update(SupplierDTO supplierDTO) {
        Supplier supplier = new Supplier();
        BeanUtils.copyProperties(supplierDTO,supplier);

        // 强制补 id！
        supplier.setId(supplierDTO.getId());

        LocalDateTime now = LocalDateTime.now();
        Long userId = Long.valueOf(StpUtil.getLoginIdAsLong());
        supplier.setUpdateTime(now);
        supplier.setUpdateUser(userId);

        this.updateById(supplier);
    }

    @Override
    public void delete(List<Long> ids) {
    this.removeByIds(ids);
    }



    // 下拉：全部供应商
    public List<Supplier> listAllSupplier() {
        List<Supplier> cache = (List<Supplier>) redisTemplate.opsForValue().get(SUPPLIER_ALL_KEY);
        if (cache != null) {
            return cache;
        }
        List<Supplier> list = supplierMapper.selectList(null);
        // 30 分钟过期
        redisTemplate.opsForValue().set(SUPPLIER_ALL_KEY, list, 1800, TimeUnit.SECONDS);
        return list;
    }

    // 根据id查单条
    public Supplier getSupplierById(Long id) {
        String key = SUPPLIER_ONE_KEY + id;
        Supplier cache = (Supplier) redisTemplate.opsForValue().get(key);
        if (cache != null) {
            return cache;
        }
        Supplier supplier = supplierMapper.selectById(id);
        redisTemplate.opsForValue().set(key, supplier, 600, TimeUnit.SECONDS);
        return supplier;
    }

    // 清空全部缓存
    public void clearSupplierAllCache() {
        homeStatisticsCache.invalidate();
        redisTemplate.delete(SUPPLIER_ALL_KEY);
    }

    // 清空单条缓存
    public void clearSupplierInfoCache(Long id) {
        redisTemplate.delete(SUPPLIER_ONE_KEY + id);
    }


}
