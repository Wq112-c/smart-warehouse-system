package com.sky.controller.user;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.sky.dto.PurchaseDTO;
import com.sky.entity.Material;
import com.sky.entity.UserOrderDetail;
import com.sky.entity.UserOrders;
import com.sky.service.MaterialService;
import com.sky.service.UserOrderDetailService;
import com.sky.vo.*;
import com.sky.mapper.UserOrdersMapper;
import com.sky.service.purchaseService;
import com.sky.service.UserOrdersService;
import com.sky.dto.UserOrdersDTO;
import com.sky.mapper.SupplierMapper;
import com.sky.result.Result;
//import io.swagger.annotations.Api;
//import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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
    private UserOrdersMapper userOrdersMapper;
    @Autowired
    private purchaseService purchaseService;
    @Autowired
    private UserOrderDetailService userOrderDetailService;
    @Autowired
    private MaterialService materialService;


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

//点击查看详细信息
@GetMapping("/order/{id}")
@SaCheckPermission("userorder:query")
public Result<OrderDetailVO> getById(@PathVariable Long id){
    UserOrders orders = userOrdersMapper.selectById(id);
    if (orders == null || (!orders.getUserId().equals(StpUtil.getLoginIdAsLong())
            && !StpUtil.hasPermission("order:listAll"))) {
        return Result.error("订单不存在");
    }
    OrderDetailVO vo = new OrderDetailVO();
    BeanUtils.copyProperties(orders, vo);

    List<UserOrderDetail> detailList = userOrderDetailService.list(
            Wrappers.<UserOrderDetail>lambdaQuery()
                    .eq(UserOrderDetail::getOrderId, orders.getId())
    );
    // 收集所有物料id
    List<Long> materialIdList = detailList.stream()
            .map(UserOrderDetail::getMaterialId)
            .collect(Collectors.toList());
    // 批量查询物料
    List<Material> materialList = materialService.listByIds(materialIdList);
    Map<Long, String> materialNameMap = materialList.stream()
            .collect(Collectors.toMap(Material::getId, Material::getMaterialName));

    // 组装带名称的明细VO
    List<UserOrderDetailVO> itemVoList = detailList.stream().map(d -> {
        UserOrderDetailVO detailVo = new UserOrderDetailVO();
        detailVo.setMaterialId(d.getMaterialId());
        detailVo.setMaterialName(materialNameMap.get(d.getMaterialId()));
        detailVo.setNum(d.getNum());
        detailVo.setPrice(d.getPrice());
        detailVo.setSubtotal(d.getSubtotal());
        return detailVo;
    }).collect(Collectors.toList());

    vo.setItemList(itemVoList);
    return Result.success(vo);
}

    @PostMapping("/submitAudit")
//    @ApiOperation("提交采购审核")
    @SaCheckPermission("purchase:submitAudit")
    public Result submitAudit(@RequestBody PurchaseDTO purchaseDTO){
        purchaseService.submitAudit(purchaseDTO);
        return Result.success();
    }


}
