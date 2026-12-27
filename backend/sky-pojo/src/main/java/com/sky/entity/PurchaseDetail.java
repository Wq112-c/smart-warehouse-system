package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseDetail {//采购明细表

    private Long id;
    //采购单id（外键，关联purchase）
    private Long purchaseId;
    //商品id
    private Long goodsId;
    //商品名称
    private String goodsName;
    //采购数量
    private Integer number;
    //单价
    private BigDecimal price;
    //小计
    private BigDecimal subTotal;
}