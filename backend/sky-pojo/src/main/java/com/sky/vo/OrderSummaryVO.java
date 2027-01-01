package com.sky.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 订单列表与首页最近订单使用的摘要，收货信息和明细只在详情接口提供。 */
@Data
public class OrderSummaryVO {
    private Long id;
    private String orderNumber;
    private BigDecimal totalAmount;
    private Integer status;
    private LocalDateTime createTime;
}
