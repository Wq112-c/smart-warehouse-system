package com.sky.vo;

import com.sky.entity.UserOrderDetail;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class UserOrderVO {
    private Long id;
    private String orderNumber; //订单号
    private LocalDateTime createTime; //下单时间
    private Integer status; //订单状态
    private BigDecimal totalAmount; //金额
    private String consignee; //收货人
    private String address; //收货地址
    private String phone; //手机号
    private List<UserOrderDetail> itemList;
}