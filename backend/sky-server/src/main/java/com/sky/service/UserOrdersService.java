package com.sky.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.sky.dto.UserOrdersDTO;
import com.sky.entity.UserOrders;
;

public interface UserOrdersService extends IService<UserOrders> {
    Long createOrder(UserOrdersDTO dto);

    void  payOrder (Long orderId, String operator);
}
