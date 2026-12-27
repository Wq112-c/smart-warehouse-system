package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseStatisticsVO {
    //采购订单数量
    private Long orderCount;
    //采购总金额（金额必须用BigDecimal，不能用double）
    private BigDecimal totalAmount;
    //采购商品总数量
    private Long totalGoodsNum;
}