package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Purchase {//采购表

    private Long id;
    //供应商id
    private Long supplierId;
    //采购总金额
    private BigDecimal totalAmount;
    //状态：0待审核 1审核通过 2驳回
    private Integer status;
    //备注
    private String remark;
    //创建时间
    private LocalDateTime createTime;
    //创建人
    private Long createUser;
}