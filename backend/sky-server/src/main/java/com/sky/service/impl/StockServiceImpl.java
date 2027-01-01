package com.sky.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.sky.cache.HomeStatisticsCache;
import com.sky.dto.StockInDTO;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Slf4j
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

    private static final int IN = 1;
    private static final int OUT = 2;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void manualIn(StockInDTO dto) {
        manual(dto, IN);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void manualOut(StockInDTO dto) {
        manual(dto, OUT);
    }

    private void manual(StockInDTO dto, int type) {
        // 方向来自接口。即使重复提交，也必须重新检查登录人和对应权限。
        String operator = Long.toString(StpUtil.getLoginIdAsLong());
        StpUtil.checkPermission(type == IN ? "stock:in" : "stock:out");
        if (dto == null || dto.getRequestId() == null || !dto.getRequestId().matches("[A-Za-z0-9_-]{1,64}")) {
            throw new BaseException("库存业务标识缺失或格式错误");
        }
        if (dto.getGoodsId() == null || dto.getGoodsId() <= 0) {
            throw new BaseException("物料ID无效");
        }
        if (dto.getRemark() != null && dto.getRemark().length() > 500) {
            throw new BaseException("库存备注不能超过500个字符");
        }
        StockRecord request = movement(dto.getGoodsId(), dto.getQuantity(), type, operator, dto.getRemark());
        try {
            stockRecordMapper.reserveManual(dto.getRequestId(), request);
            StockRecord saved = stockRecordMapper.lockManual(dto.getRequestId());
            if (saved == null || !operator.equals(saved.getOperator()) || !request.getGoodsId().equals(saved.getGoodsId())
                    || !request.getType().equals(saved.getType()) || !request.getNum().equals(saved.getNum())
                    || !Objects.equals(request.getRemark(), saved.getRemark())) {
                throw new BaseException("库存业务标识冲突，请核对原操作");
            }
            // 正数出入库不可能产生 0 → 0。这只是本事务尚未完成的占位，任何失败都回滚。
            if (saved.getStockBefore() != 0 || saved.getStockAfter() != 0) {
                return;
            }
            Material material = materialService.getById(request.getGoodsId());
            if (material == null) {
                throw new BaseException("物料不存在");
            }
            changeQuantity(saved, material);
            if (stockRecordMapper.finishManual(saved) != 1) {
                throw new BaseException("库存流水保存失败，请使用原业务标识重试");
            }
            homeStatisticsCache.invalidate();
        } catch (DataAccessException ex) {
            log.error("手工出入库失败，业务标识={}", dto.getRequestId(), ex);
            throw new BaseException("库存操作未完成，请使用原业务标识重试");
        }
    }

    // 订单审核仍由订单状态控制，不占用手工单号。
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void outStock(Long goodsId, Integer num, String operator, String remark) {
        saveOrderMovement(movement(goodsId, num, OUT, operator, remark));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addStock(Long goodsId, Integer num, long operator, String remark) {
        saveOrderMovement(movement(goodsId, num, IN, Long.toString(operator), remark));
    }

    private StockRecord movement(Long goodsId, Integer num, int type, String operator, String remark) {
        if (num == null || num <= 0) {
            throw new BaseException("出入库数量必须为正整数");
        }
        return StockRecord.builder().goodsId(goodsId).num(num).type(type).operator(operator)
                .remark(remark).createTime(LocalDateTime.now()).build();
    }

    private void saveOrderMovement(StockRecord record) {
        changeQuantity(record, null);
        if (stockRecordMapper.insert(record) != 1) {
            throw new BaseException("库存流水保存失败");
        }
        homeStatisticsCache.invalidate();
    }

    private void changeQuantity(StockRecord record, Material material) {
        Long goodsId = record.getGoodsId();
        int num = record.getNum();
        LambdaQueryWrapper<Stock> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Stock::getGoodsId, goodsId);
        Stock stock = stockMapper.selectOne(wrapper);
        int before = stock == null || stock.getQuantity() == null ? 0 : stock.getQuantity();
        if (record.getType() == OUT && before < num) {
            throw new BaseException("库存不足，无法出库");
        }
        if (record.getType() == IN && before > Integer.MAX_VALUE - num) {
            throw new BaseException("库存数量超出范围");
        }
        int after = record.getType() == IN ? before + num : before - num;
        if (stock == null) {
            stock = new Stock();
            stock.setGoodsId(goodsId);
            stock.setQuantity(after);
            Material m = material == null ? materialService.getById(goodsId) : material;
            if (m != null) {
                stock.setWarnNum(m.getSafeQty());
            }
            stock.setCreateTime(LocalDateTime.now());
            stock.setUpdateTime(LocalDateTime.now());
            if (stockMapper.insert(stock) != 1) {
                throw new BaseException("库存创建失败");
            }
        } else {
            stock.setQuantity(after);
            updateQuantity(stock);
        }
        record.setStockBefore(before);
        record.setStockAfter(after);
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
