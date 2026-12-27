package com.sky.dto;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class MaterialDTO {
    private String materialName;
    private Long categoryId;
    private String spec;
    private String unit;
    private BigDecimal unitPrice;
    private Integer safeQty;
    private Integer status;
    private String remark;
}