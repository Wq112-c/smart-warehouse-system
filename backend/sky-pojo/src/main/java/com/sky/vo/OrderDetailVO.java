package com.sky.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class OrderDetailVO {
    private Long id;
    private String orderNumber;
    private Long userId;
    private Long supplierId;
    private String consignee;
    private String phone;
    private String address;
    private String remark;
    private Integer status;
    private BigDecimal totalAmount;
    private List<UserOrderDetailVO> itemList;
}