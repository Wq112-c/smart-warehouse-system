package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockStatisticsVO {//代表商品库存信息
    private Long stockId;
    private Long goodsId;
    private Long stockNum;      //当前库存
    private Long warnNum;       //预警线
    private Boolean isWarn;     //是否预警 true=库存警告
}