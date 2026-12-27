package com.sky.service.impl;

import com.sky.cache.HomeStatisticsCache;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sky.entity.User;
import com.sky.entity.UserOrderDetail;
import com.sky.entity.UserOrderDetailItem;
import com.sky.exception.BaseException;
import com.sky.mapper.MaterialMapper;
import com.sky.mapper.UserMapper;
import com.sky.mapper.UserOrdersMapper;
import com.sky.dto.UserOrdersDTO;
import com.sky.entity.UserOrders;
import com.sky.service.UserOrderDetailService;
import com.sky.service.UserOrdersService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class UserOrdersServiceImpl extends ServiceImpl<UserOrdersMapper, UserOrders>
        implements UserOrdersService {
    @Autowired
    private HomeStatisticsCache homeStatisticsCache;


    @Autowired
    private UserMapper userMapper;

    @Resource
    private UserOrderDetailService userorderDetailService;

    @Resource
    private MaterialMapper materialMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createOrder(UserOrdersDTO dto) {
        if (dto == null || dto.getGoodsList() == null || dto.getGoodsList().isEmpty()) {
            throw new BaseException("订单至少需要一条物料明细");
        }
        List<UserOrderDetail> detailList = new ArrayList<>();
        for (UserOrderDetailItem item : dto.getGoodsList()) {
            if (item == null || item.getGoodsId() == null || item.getGoodsId() <= 0) {
                throw new BaseException("订单物料不能为空");
            }
            if (item.getNum() == null || item.getNum() <= 0) {
                throw new BaseException("订单数量必须为正整数");
            }
            BigDecimal price = item.getPrice();
            if (price == null || price.signum() < 0 || price.stripTrailingZeros().scale() > 2) {
                throw new BaseException("物料单价须为非负数，最多两位小数");
            }
            UserOrderDetail detail = new UserOrderDetail();
            detail.setMaterialId(item.getGoodsId());
            detail.setNum(item.getNum());
            detail.setPrice(price);
            detail.setSubtotal(price.multiply(BigDecimal.valueOf(item.getNum())));
            detailList.add(detail);
        }
        Set<Long> ids = detailList.stream().map(UserOrderDetail::getMaterialId).collect(Collectors.toSet());
        if (materialMapper.selectBatchIds(ids).size() != ids.size()) {
            throw new BaseException("订单中有不存在的物料");
        }

        BigDecimal totalAmount = detailList.stream()
                .map(UserOrderDetail::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);//订单明细集合求和，汇总所有明细的小计（subtotal）得到总金额

        Long loginId = Long.valueOf(StpUtil.getLoginIdAsLong());
        UserOrders order = new UserOrders();
        order.setUserId(loginId);
        order.setSupplierId(dto.getSupplierId());

        User user = userMapper.selectById(loginId);
        String consignee = "";
        String phone = "";
        String address = "";
        if (user != null) {
            consignee = user.getConsignee() == null ? "" : user.getConsignee();
            phone = user.getPhone() == null ? "" : user.getPhone();
            address = user.getAddress() == null ? "" : user.getAddress();
        }
        order.setConsignee(consignee);
        order.setPhone(phone);
        order.setAddress(address);

        order.setRemark(dto.getRemark());
        order.setStatus(UserOrders.STATUS_PENDING);
        order.setTotalAmount(totalAmount);

        String orderNumber = System.currentTimeMillis() + String.format("%04d", Integer.valueOf((int)(Math.random() * 10000)));
        order.setOrderNumber(orderNumber);

        order.setCreateUser(loginId);
        order.setUpdateUser(loginId);
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());

        if (!this.save(order)) {
            throw new BaseException("保存订单失败");
        }
        Long orderId = order.getId();

        detailList.forEach(d -> {
            d.setOrderId(orderId);
            d.setCreateTime(LocalDateTime.now());
            d.setUpdateTime(LocalDateTime.now());
        });
        if (!userorderDetailService.saveBatch(detailList)) {
            throw new BaseException("保存订单明细失败");
        }
        homeStatisticsCache.invalidate();
        return orderId;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void  payOrder (Long orderId, String operator) {
        // 1. 查询这个订单全部明细
        List<UserOrderDetail> detailList = userorderDetailService.lambdaQuery()
                .eq(UserOrderDetail::getOrderId, orderId)
                .list();//在 user_order_detail 表，查出 order_id 等于传入值的全部订单明细数据。

        if (detailList.isEmpty() || detailList.stream().anyMatch(d -> d.getNum() == null || d.getNum() <= 0)) {
            throw new BaseException("订单缺少有效物料明细");
        }
        boolean updated = lambdaUpdate()
                .eq(UserOrders::getId, orderId)
                .eq(UserOrders::getUserId, StpUtil.getLoginIdAsLong())
                .eq(UserOrders::getStatus, UserOrders.STATUS_PENDING)
                .set(UserOrders::getStatus, UserOrders.STATUS_PAID)
                .set(UserOrders::getUpdateTime, LocalDateTime.now())
                .update();
        if (!updated) {
            throw new BaseException("订单不存在或不在待付款状态");
        }
        homeStatisticsCache.invalidate();
    }
}