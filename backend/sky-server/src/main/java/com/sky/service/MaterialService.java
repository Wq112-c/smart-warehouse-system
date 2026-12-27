package com.sky.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.sky.dto.UpdateMaterialDTO;
import com.sky.dto.MaterialDTO;
import com.sky.entity.Material;

import java.util.Collection;

public interface MaterialService extends IService<Material> {

   void update(UpdateMaterialDTO updateMaterialDTO);

    // 批量删除
    boolean removeByIds(Collection<?> idList);

    void saveLogistics(MaterialDTO logisticsDTO);

}
