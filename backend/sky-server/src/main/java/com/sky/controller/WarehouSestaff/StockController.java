package com.sky.controller.WarehouSestaff;


import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.sky.dto.StockInDTO;
import com.sky.dto.StockSearchDTO;
import com.sky.entity.Stock;
import com.sky.entity.StockRecord;
import com.sky.mapper.StockMapper;
import com.sky.result.Result;
import com.sky.service.StockService;
//import io.swagger.annotations.Api;
import com.sky.vo.StockVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/stock")
//@Api(tags = "库存相关接口")
public class StockController {

    @Autowired
    private StockService stockService;

    @Autowired
    private StockMapper stockMapper;

    //查询商品出入库流水
    @GetMapping("/record/{goodsId}")
    @SaCheckPermission("stock:record")
    public Result<List<StockRecord>> getRecord(@PathVariable Long goodsId){
        List<StockRecord> recordList = stockService.getRecordByGoodsId(goodsId);
        return Result.success(recordList);
    }
    /**
     * 入库接口
     */
    @SaCheckPermission("stock:in")
    @PostMapping("/in")
    public Result<?> stockIn(@RequestBody StockInDTO dto){
        // 当前登录人，前端不用传
        Long operateUserId = StpUtil.getLoginIdAsLong();
        stockService.addStock(dto.getGoodsId(), dto.getQuantity(), operateUserId, dto.getRemark());
        return Result.success();
    }

    /**
     * 出库接口
     */
    @PostMapping("/out")
    @SaCheckPermission("stock:out")
    public Result<String> outStock(@RequestBody StockInDTO dto) {
        Long operateUserId = StpUtil.getLoginIdAsLong();
        stockService.outStock(dto.getGoodsId(), dto.getQuantity(), String.valueOf(operateUserId), dto.getRemark());
        return Result.success("出库成功");
    }
    //根据id查询单个商品库存
    @GetMapping("/{goodsId}")
    @SaCheckPermission("stock:query")
    public Result<Stock> getStock(@PathVariable Long goodsId){
        Stock stock = stockService.getStockById(goodsId);
        return Result.success(stock);
    }
    //【新增】查询所有商品库存
    @GetMapping("/all")
    @SaCheckPermission("stock:query")
    public Result<List<Stock>> listAllStock(){
        List<Stock> list = stockService.getAllStock();
        return Result.success(list);
    }

    //分页查询接口
    @SaCheckPermission("stock:query")
    @GetMapping("/list")
    public Result<IPage<StockVO>> list(StockSearchDTO dto) {
        IPage<StockVO> page = stockService.pageList(dto);
        return Result.success(page);
    }
}
