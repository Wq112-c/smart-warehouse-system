package com.sky.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.sky.entity.Purchase;
import com.sky.vo.PurchaseStatisticsVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;


@Mapper
public interface PurchaseMapper extends BaseMapper<Purchase> {

     Purchase getById(Long id) ;

     void update(Purchase purchase);

     PurchaseStatisticsVO statistics(@Param("startTime") LocalDateTime startTime,
                                     @Param("endTime") LocalDateTime endTime);


}
