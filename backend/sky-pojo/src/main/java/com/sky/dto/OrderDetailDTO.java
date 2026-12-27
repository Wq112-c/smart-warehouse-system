package com.sky.dto;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class OrderDetailDTO {
    /**
     * 菜品id
     */
    private Long dishId;

    /**
     * 菜品名称
     */
    private String dishName;

    /**
     * 菜品单价
     */
    private BigDecimal price;

    /**
     * 购买数量/份数
     */
    private Integer number;
}