package com.sky.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class UserOrderDetailVO {
    private Long materialId;
    private String materialName; // 物料名称
    private Integer num;
    private BigDecimal price;
    private BigDecimal subtotal;
}