package com.sky.mapper;


import com.sky.entity.PurchaseDetail;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface PurchaseDetailMapper {
  List<PurchaseDetail> listByPurchaseId(@Param("purchaseId") Long id);
}
