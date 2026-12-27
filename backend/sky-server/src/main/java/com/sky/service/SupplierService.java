package com.sky.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.sky.dto.SupplierDTO;
import com.sky.entity.Supplier;
import com.sky.vo.SupplierVO;

import java.util.List;

public interface SupplierService extends IService<Supplier> {

    SupplierVO getById(Long id) ;

    void saveSupplier(SupplierDTO supplierDTO);

    void update(SupplierDTO supplierDTO);

    void delete(List<Long> ids);

    List<Supplier> listAllSupplier();

    void clearSupplierInfoCache(Long id);

    void clearSupplierAllCache();
}
