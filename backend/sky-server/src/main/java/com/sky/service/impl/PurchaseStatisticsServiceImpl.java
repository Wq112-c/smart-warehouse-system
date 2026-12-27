package com.sky.service.impl;


import com.sky.exception.BaseException;
import com.sky.mapper.PurchaseMapper;
import com.sky.service.PurchaseStatisticsService;
import com.sky.vo.PurchaseStatisticsVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class PurchaseStatisticsServiceImpl implements PurchaseStatisticsService {

    @Autowired
    private PurchaseMapper purchaseMapper;
    @Override
    public PurchaseStatisticsVO getPurchaseStat(LocalDateTime startTime, LocalDateTime endTime) {
        if (startTime == null || endTime == null || startTime.isAfter(endTime)) {
            throw new BaseException("采购统计时间范围无效");
        }
        return purchaseMapper.statistics(startTime, endTime);
    }
}
