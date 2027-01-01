package com.sky.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.sky.entity.Purchase;
import com.sky.vo.PurchaseStatisticsVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;


@Mapper
public interface PurchaseMapper extends BaseMapper<Purchase> {

    Purchase findVisible(@Param("id") Long id, @Param("userId") long userId,
                         @Param("admin") boolean admin);

    int resubmitRejected(@Param("id") Long id, @Param("userId") long userId,
                          @Param("admin") boolean admin);

    int auditPending(@Param("id") Long id, @Param("auditStatus") Integer auditStatus);

    PurchaseStatisticsVO statistics(@Param("startTime") LocalDateTime startTime,
                                     @Param("endTime") LocalDateTime endTime);


}
