package com.sky.service.impl;

import com.sky.cache.HomeStatisticsCache;
import com.sky.exception.BaseException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.sky.dto.StockSearchDTO;
import com.sky.entity.Material;
import com.sky.mapper.StockMapper;
import com.sky.entity.Stock;
import com.sky.entity.StockRecord;
import com.sky.mapper.StockRecordMapper;
import com.sky.service.MaterialService;
import com.sky.service.StockService;
import com.sky.vo.StockVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class StockServiceImpl implements StockService {
    @Autowired
    private HomeStatisticsCache homeStatisticsCache;



    @Resource
    private StockMapper stockMapper;
    @Resource
    private StockRecordMapper stockRecordMapper;

    @Autowired
    private MaterialService materialService;


//    @Override
//    @Transactional(rollbackFor = Exception.class)
//    public void inStock(Long goodsId, Integer num, String operator, String remark) {
//        // 查询库存
//        Stock stock = stockMapper.select(goodsId);
//        Integer beforeStock = stock.getQuantity();
//        Integer afterStock = Integer.valueOf(beforeStock + num);
//        // 如果是出库（num < 0），校验库存充足
//        if (num < 0 && afterStock < 0) {
//            throw new RuntimeException("库存不足！");
//        }
//
//        // 更新库存主表
//        stock.setQuantity(afterStock);
//        stockMapper.updateStockWithVersion(stock);
//
//        // 新增流水记录
//        StockRecord record = new StockRecord();
//        record.setGoodsId(goodsId);
//        record.setType(Integer.valueOf(num > 0 ? 1 : 2)); // 1入库，2出库
//        record.setNum(num);
//        record.setStockBefore(beforeStock);
//        record.setStockAfter(afterStock);
//        record.setOperator(operator);
//        record.setRemark(remark);
//        record.setCreateTime(LocalDateTime.now());
//        stockRecordMapper.insert(record);
//    }

//    @Override
//    @Transactional(rollbackFor = Exception.class)
//    public void outStock(Long goodsId, Integer num, String operator, String remark) {
//        Stock stock = stockMapper.select(goodsId);
//        // 校验库存
//        if (stock.getQuantity() < num) {
//            throw new BaseException("库存不足，无法出库");
//        }
//        Integer beforeStock = stock.getQuantity();
//        Integer afterStock = Integer.valueOf(beforeStock - num);
//
//        stock.setQuantity(afterStock);
//        stockMapper.updateStockWithVersion(stock);
//
//        //新增出库流水
//        StockRecord record = new StockRecord();
//        record.setGoodsId(goodsId);
//        record.setType(Integer.valueOf(2)); //2出库
//        record.setNum(num);
//        record.setStockBefore(beforeStock);
//        record.setStockAfter(afterStock);
//        record.setOperator(operator);
//        record.setRemark(remark);
//        record.setCreateTime(LocalDateTime.now());
//        stockRecordMapper.insert(record);
//
//
//    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void outStock(Long goodsId, Integer num, String operator, String remark) {
        if (num == null || num <= 0) {
            throw new BaseException("出入库数量必须为正整数");
        }
        LambdaQueryWrapper<Stock> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Stock::getGoodsId, goodsId);
        Stock stock = stockMapper.selectOne(wrapper);

        // 库存不存在 / 数量为空 / 库存不够，直接报错
        if (stock == null || stock.getQuantity() == null || stock.getQuantity() < num) {
            throw new RuntimeException("库存不足，无法出库");
        }

        Integer beforeStock = stock.getQuantity();
        Integer afterStock = beforeStock - num;
        stock.setQuantity(afterStock);
        // 保留你原来的乐观锁更新方法
        updateQuantity(stock);

        // 出库流水 type=2
        StockRecord record = new StockRecord();
        record.setGoodsId(goodsId);
        record.setType(2);
        record.setNum(num);
        record.setStockBefore(beforeStock);
        record.setStockAfter(afterStock);
        record.setOperator(operator);
        record.setRemark(remark);
        record.setCreateTime(LocalDateTime.now());
        stockRecordMapper.insert(record);
        homeStatisticsCache.invalidate();
    }

    //【新增】查询单个商品库存
    @Override
    public Stock getStockById(Long goodsId) {
        return stockMapper.select(goodsId);
    }

    //【新增】查询全部商品库存
    @Override
    public List<Stock> getAllStock() {
        return stockMapper.selectAllStock();
    }

    //【新增】查询该商品出入库流水
    @Override
    public List<StockRecord> getRecordByGoodsId(Long goodsId) {
        return stockRecordMapper.selectRecordByGoodsId(goodsId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addStock(Long goodsId, Integer num, long operator, String remark) {
        if (num == null || num <= 0) {
            throw new BaseException("出入库数量必须为正整数");
        }
        LambdaQueryWrapper<Stock> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Stock::getGoodsId, goodsId);
        Stock stock = stockMapper.selectOne(wrapper);

        Integer beforeNum = 0;
        if (stock == null) {
            stock = new Stock();
            stock.setGoodsId(goodsId);
            stock.setQuantity(num);
            Material m = materialService.getById(goodsId);
            if (m != null) {
                stock.setWarnNum(m.getSafeQty());
            }
            stock.setCreateTime(LocalDateTime.now());
            stock.setUpdateTime(LocalDateTime.now());
            stockMapper.insert(stock);
        } else {
            beforeNum = stock.getQuantity() == null ? 0 : stock.getQuantity();
            if (beforeNum > Integer.MAX_VALUE - num) {
                throw new BaseException("库存数量超出范围");
            }
            stock.setQuantity(beforeNum + num);
            updateQuantity(stock);
        }

        StockRecord record = new StockRecord();
        record.setGoodsId(goodsId);
        record.setType(1);
        record.setNum(num);
        record.setStockBefore(beforeNum);
        record.setStockAfter(beforeNum + num);
        record.setOperator(String.valueOf(operator));
        record.setRemark(remark);
        record.setCreateTime(LocalDateTime.now());
        stockRecordMapper.insert(record);
        homeStatisticsCache.invalidate();
    }

    @Override
    public IPage<StockVO> pageList(StockSearchDTO dto) {
        Page<StockVO> page = new Page<>(dto.getPageNum(), dto.getPageSize());
        return stockMapper.selectStockPage(page, dto);
    }

    private void updateQuantity(Stock stock) {
        if (stockMapper.updateStockWithVersion(stock) != 1) {
            throw new BaseException("库存已变动，请刷新后重试");
        }
    }
}
