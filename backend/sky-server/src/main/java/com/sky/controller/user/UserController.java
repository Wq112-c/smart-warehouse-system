package com.sky.controller.user;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.sky.dto.PurchaseDTO;
import com.sky.vo.*;
import com.sky.service.purchaseService;
import com.sky.service.UserOrdersService;
import com.sky.dto.UserOrdersDTO;
import com.sky.mapper.SupplierMapper;
import com.sky.result.Result;
//import io.swagger.annotations.Api;
//import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/user/user")
//@Api(tags = "用户相关接口")
@Slf4j
public class UserController {

    @Autowired
    private SupplierMapper supplierMapper;
    @Autowired
    private UserOrdersService userOrdersService;
    @Autowired
    private purchaseService purchaseService;


    //确认下单(设置状态变为已付款)
    @SaCheckPermission("userorder:add")
    @PostMapping("/out/{orderId}")
    public Result<Void> orderOut(@PathVariable Long orderId) {
        String operator = StpUtil.getLoginIdAsString();
        userOrdersService. payOrder (orderId, operator);
        return Result.success();
    }


    @GetMapping("/{id}")
//    @ApiOperation("查看采购进度（采购详情）")
    @SaCheckPermission("purchase:query")
    public Result<PurchaseVO> getPurchaseDetail(@PathVariable Long id){
        PurchaseVO purchaseVO = purchaseService.getDetail(id);
        return Result.success(purchaseVO);
    }

    @GetMapping
//    @ApiOperation("查询供应商")
    @SaCheckPermission("supplier:query")
    public Result<List<SupplierVO>> list() {
        List<SupplierVO> list = supplierMapper.list();
        return Result.success(list);
    }

    //创建订单表
    @SaCheckPermission("userorder:add")
    @PostMapping("/createOrder")
    public Result<String> createOrder(@RequestBody UserOrdersDTO dto) {
        Long orderId = userOrdersService.createOrder(dto);
        return Result.success(String.valueOf(orderId));
    }

    @GetMapping("/order/{id}")
    @SaCheckPermission("userorder:query")
    public Result<OrderDetailVO> getById(@PathVariable Long id) {
        return Result.success(userOrdersService.getOrderDetail(id));
    }

    @PostMapping("/submitAudit")
//    @ApiOperation("提交采购审核")
    @SaCheckPermission("purchase:submitAudit")
    public Result submitAudit(@RequestBody PurchaseDTO purchaseDTO){
        purchaseService.submitAudit(purchaseDTO);
        return Result.success();
    }


}
