package com.sky.service;

import com.sky.vo.PurchaseStatisticsVO;

import java.time.LocalDateTime;

public interface PurchaseStatisticsService {

    PurchaseStatisticsVO getPurchaseStat(LocalDateTime startTime, LocalDateTime endTime);
}
