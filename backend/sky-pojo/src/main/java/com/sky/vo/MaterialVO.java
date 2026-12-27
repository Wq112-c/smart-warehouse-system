package com.sky.vo;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class MaterialVO {
    private Long id;
    private String materialName;
    private Long categoryId;
    private String categoryName; // 分类名称，连表查出来给前端展示
    private String spec;
    private String unit;
    private BigDecimal unitPrice;
    private Integer safeQty;
    private Integer status;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
