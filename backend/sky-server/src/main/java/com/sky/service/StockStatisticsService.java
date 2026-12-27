package com.sky.service;

import com.sky.vo.StockStatisticsVO;

import java.util.List;

//接口 StockStatisticsService
public interface StockStatisticsService {
    List<StockStatisticsVO> getAllStock();
    List<StockStatisticsVO> getWarnStock();
}