package com.sky.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class CartVO {
    private Long id;
    private Long materialId;
    private String materialName;
    private String spec;
    private String unit;
    private Integer num;
    private Integer version;
    private BigDecimal price;
}