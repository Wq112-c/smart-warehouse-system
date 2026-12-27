package com.sky.mapper;

import com.sky.vo.PurchaseStatisticsVO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;

@Mapper
public interface PurchaseOrderMapper {
    PurchaseStatisticsVO  countPurchaseOrder(LocalDateTime start, LocalDateTime end) ;
}
