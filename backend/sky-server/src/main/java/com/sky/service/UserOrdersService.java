package com.sky.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.sky.dto.UserOrdersDTO;
import com.sky.entity.UserOrders;
import com.sky.vo.OrderDetailVO;
import com.sky.vo.OrderSummaryVO;

public interface UserOrdersService extends IService<UserOrders> {
    Page<OrderSummaryVO> listOrders(Long page, Long pageSize);

    OrderDetailVO getOrderDetail(Long id);

    Long createOrder(UserOrdersDTO dto);

    void  payOrder (Long orderId, String operator);
}
