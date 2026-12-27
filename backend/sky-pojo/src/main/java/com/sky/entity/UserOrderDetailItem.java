package com.sky.entity;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.sky.json.QuantityDeserializer;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class UserOrderDetailItem {
    private Long goodsId;
    @JsonDeserialize(using = QuantityDeserializer.class)
    private Integer num;
    private BigDecimal price;
    // 小计 = num * price，后端算，不要让前端信任这个值
}