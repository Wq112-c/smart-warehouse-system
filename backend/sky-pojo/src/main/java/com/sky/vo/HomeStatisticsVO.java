package com.sky.vo;

import lombok.Data;

@Data
public class HomeStatisticsVO {
    private Long materialCount;     //物料总数
    private Long supplierCount;    //供应商总数
    private Long orderCount;       //订单总数
    private Long stockWarnCount;   //库存预警数量

    private Long todayOrderCount;    // 今日新增订单
    private Long finishOrderCount;   // 已完成订单
    private Long waitPurchaseCount;  // 待采购数量
}