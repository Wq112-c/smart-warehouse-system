package com.sky.controller.admin;

import com.sky.cache.HomeStatisticsCache;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.sky.exception.BaseException;
import com.sky.entity.UserOrderDetail;
import com.sky.entity.UserOrders;
import com.sky.mapper.PurchaseMapper;
import com.sky.constant.StatusConstant;
import com.sky.entity.Purchase;
import com.sky.result.Result;
//import io.swagger.annotations.Api;
//import io.swagger.annotations.ApiOperation;
import com.sky.service.*;
import com.sky.vo.UserOrderVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/admin/admin")
//@Api(tags = "管理员相关接口")
@Slf4j
public class AdminController {
    @Autowired
    private HomeStatisticsCache homeStatisticsCache;


    @Autowired
    private PurchaseMapper purchaseMapper;

    @Autowired
    private UserOrdersService userOrdersService;

    @Autowired
    private UserOrderDetailService userOrderDetailService;

    @Autowired
    private StockService stockService;

    //仓库管理员审核入库
    @SaCheckPermission("stock:in")
    @PutMapping("/audit/pass/{orderId}")
    @Transactional(rollbackFor = Exception.class)
    public Result<?> auditPass(@PathVariable Long orderId) {
        UserOrders order = userOrdersService.lambdaQuery()
                .eq(UserOrders::getId, orderId).last("FOR UPDATE").one();
        if (order == null || !Objects.equals(order.getStatus(), UserOrders.STATUS_PAID)) {
            return Result.error("只能审核已付款订单");
        }
        order.setStatus(UserOrders.STATUS_INBOUND);
        if (!userOrdersService.updateById(order)) {
            throw new BaseException("更新订单状态失败");
        }

        //根据订单id，查询出这个订单下所有的订单明细记录，放到List集合里。
        List<UserOrderDetail> detailList = userOrderDetailService.lambdaQuery()
                .eq(UserOrderDetail::getOrderId, order.getId())
                .list();//service.lambdaQuery() → 加条件 → .list()拿集合；.getOne()拿单条

        if (detailList.isEmpty()) {
            throw new BaseException("订单缺少物料明细");
        }
        Long loginId = StpUtil.getLoginIdAsLong();

        String stockRemark = order.getRemark() + "【订单审核入库，订单号：" + orderId + "】";
        for (UserOrderDetail d : detailList) {
            stockService.addStock(d.getMaterialId(), d.getNum(), loginId, stockRemark);
        }
        return Result.success("审核入库成功");
    }

    @SaCheckPermission("purchase:audit")
    @PutMapping("/audit")
//    @ApiOperation("采购单审核")
    public Result audit(Long id, Integer auditStatus) {//传入的参数不写注解默认是RequestParam
        Purchase oldPurchase = purchaseMapper.selectById(id);
        if(oldPurchase == null){
            return Result.error("采购单不存在");
        }
        Purchase purchase = new Purchase();
        purchase.setId(id);
        if(auditStatus == 1){
            //审核通过
            purchase.setStatus(StatusConstant.PURCHASE_AUDIT_PASS);
        }else {
            //驳回
            purchase.setStatus(StatusConstant.PURCHASE_AUDIT_REJECT);
        }
        purchaseMapper.update(purchase);
        homeStatisticsCache.invalidate();
        return Result.success();
    }

    //审核出库
    @SaCheckPermission("stock:out")
    @PutMapping("/audit/out/{orderId}")
    @Transactional(rollbackFor = Exception.class)
    public Result<?> auditOut(@PathVariable Long orderId) {
        UserOrders order = userOrdersService.lambdaQuery()
                .eq(UserOrders::getId, orderId).last("FOR UPDATE").one();
        // 只能是已入库（status=3）的订单才能出库
        if (order == null || !Objects.equals(order.getStatus(), UserOrders.STATUS_INBOUND)) {
            return Result.error("只能对已入库的订单执行出库");
        }
        // 修改订单状态为已出库
        order.setStatus(UserOrders.STATUS_COMPLETED);
        if (!userOrdersService.updateById(order)) {
            throw new BaseException("更新订单状态失败");
        }

        List<UserOrderDetail> detailList = userOrderDetailService.lambdaQuery()
                .eq(UserOrderDetail::getOrderId, orderId)
                .list();

        if (detailList.isEmpty()) {
            throw new BaseException("订单缺少物料明细");
        }
        Long loginId = StpUtil.getLoginIdAsLong();

        for (UserOrderDetail d : detailList) {
            stockService.outStock(d.getMaterialId(), d.getNum(), String.valueOf(loginId), "订单审核出库，订单号：" + orderId);
        }
        return Result.success("审核出库成功");
    }


    @SaCheckPermission("userorder:query")
    @GetMapping("/list")
    public Result<Page<UserOrderVO>> orderList(
            @RequestParam(defaultValue = "1") Long page,
            @RequestParam(defaultValue = "10") Long pageSize
    ){
        Long loginId = StpUtil.getLoginIdAsLong();
        Page<UserOrders> pageObj = new Page<>(page,pageSize);
        LambdaQueryWrapper<UserOrders> wrapper = Wrappers.lambdaQuery();
        //管理员看全部，普通用户只看自己订单
        if(!StpUtil.hasPermission("order:listAll")){
            wrapper.eq(UserOrders::getUserId,loginId);
        }
        wrapper.orderByDesc(UserOrders::getCreateTime);
        Page<UserOrders> orderPage = userOrdersService.page(pageObj,wrapper);

        List<UserOrderVO> voList = orderPage.getRecords().stream().map(order->{
            UserOrderVO vo = new UserOrderVO();
            BeanUtils.copyProperties(order,vo);
            List<UserOrderDetail> detailList = userOrderDetailService.list(
                    Wrappers.<UserOrderDetail>lambdaQuery().eq(UserOrderDetail::getOrderId,order.getId())
            );
            vo.setItemList(detailList);
            return vo;
        }).collect(Collectors.toList());

        Page<UserOrderVO> voPage = new Page<>();
        BeanUtils.copyProperties(orderPage,voPage);
        voPage.setRecords(voList);
        return Result.success(voPage);
    }


}
