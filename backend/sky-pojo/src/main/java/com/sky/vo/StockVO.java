package com.sky.vo;

import lombok.Data;

@Data
public class StockVO {
    // stock表字段
    private Long goodsId;
    private Integer quantity;
    private Integer warnNum;

    // material表拿过来的名字
    private String goodsName;
}