package com.sky.controller.Home;

import com.sky.cache.HomeStatisticsCache;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.sky.entity.Purchase;
import com.sky.entity.Stock;
import com.sky.entity.UserOrders;
import com.sky.mapper.*;
import com.sky.result.Result;
import com.sky.vo.HomeStatisticsVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/home")
public class HomeController {
    @Autowired
    private HomeStatisticsCache homeStatisticsCache;


    @Autowired
    private MaterialMapper materialMapper;
    @Autowired
    private SupplierMapper supplierMapper;
    @Autowired
    private UserOrdersMapper orderMapper;
    @Autowired
    private StockMapper stockMapper;
    @Autowired
    private PurchaseMapper purchaseMapper;

    @GetMapping("/statistics")
    @SaCheckPermission("home:statistics")
    public Result<HomeStatisticsVO> getStatistics() {
        if (!cn.dev33.satoken.stp.StpUtil.hasPermission("order:listAll")) {
            return Result.error("无权查看全局统计");
        }
        return Result.success(homeStatisticsCache.getOrLoad(this::loadStatistics));
    }

    private HomeStatisticsVO loadStatistics() {
        HomeStatisticsVO vo = new HomeStatisticsVO();
        vo.setMaterialCount(materialMapper.selectCount(null));
        vo.setSupplierCount(supplierMapper.selectCount(null));
        vo.setOrderCount(orderMapper.selectCount(null));

        LambdaQueryWrapper<Stock> stockWrapper = Wrappers.lambdaQuery();
        stockWrapper.apply("quantity < warn_num");
        vo.setStockWarnCount(stockMapper.selectCount(stockWrapper));

        LambdaQueryWrapper<UserOrders> todayOrderWrapper = Wrappers.lambdaQuery();
        todayOrderWrapper.ge(UserOrders::getCreateTime, LocalDate.now().atStartOfDay());
        vo.setTodayOrderCount(orderMapper.selectCount(todayOrderWrapper));

        LambdaQueryWrapper<UserOrders> finishWrapper = Wrappers.lambdaQuery();
        finishWrapper.eq(UserOrders::getStatus, UserOrders.STATUS_COMPLETED);
        vo.setFinishOrderCount(orderMapper.selectCount(finishWrapper));

        LambdaQueryWrapper<Purchase> purchaseWrapper = Wrappers.lambdaQuery();
        purchaseWrapper.eq(Purchase::getStatus, com.sky.constant.StatusConstant.PURCHASE_PENDING_AUDIT);
        vo.setWaitPurchaseCount(purchaseMapper.selectCount(purchaseWrapper));

        return vo;
    }
}
