package com.sky.service.impl;

import com.sky.mapper.StockMapper;
import com.sky.service.StockStatisticsService;
import com.sky.vo.StockStatisticsVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class StockStatisticsServiceImpl implements StockStatisticsService {

    @Autowired
    private StockMapper stockMapper;

    @Override
    public List<StockStatisticsVO> getAllStock() {
        List<StockStatisticsVO> list = stockMapper.selectStockList();
        //循环计算是否触发预警
        for (StockStatisticsVO vo : list) {
            boolean warn = vo.getStockNum() <= vo.getWarnNum();
            vo.setIsWarn(Boolean.valueOf(vo.getStockNum() <= vo.getWarnNum()));
        }
        return list;
    }

    @Override
    public List<StockStatisticsVO> getWarnStock() {
        List<StockStatisticsVO> list = stockMapper.selectWarnStockList();
        for (StockStatisticsVO vo : list) {
            vo.setIsWarn(Boolean.valueOf(vo.getStockNum() <= vo.getWarnNum()));
        }
        return list;
    }
}