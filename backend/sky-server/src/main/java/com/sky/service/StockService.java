package com.sky.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.sky.dto.StockSearchDTO;
import com.sky.entity.Stock;
import com.sky.entity.StockRecord;
import com.sky.vo.StockVO;

import java.util.List;

public interface StockService {
//    void inStock(Long goodsId, Integer num, String operator, String remark);

    void outStock(Long goodsId, Integer num, String operator, String remark);


    Stock getStockById(Long goodsId);
    //【新增】查询全部商品库存
    List<Stock> getAllStock();
    //【新增】根据商品id查询流水记录
    List<StockRecord> getRecordByGoodsId(Long goodsId);

    void addStock(Long goodsId, Integer num, long operator, String remark);

    IPage<StockVO> pageList(StockSearchDTO dto);
}
