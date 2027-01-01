package com.sky.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.sky.json.QuantityDeserializer;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class UserOrderDetailItem {
    private Long goodsId;
    // 仅购物车结算提供，直接选购时留空。
    private Long cartId;
    @JsonDeserialize(using = QuantityDeserializer.class)
    private Integer num;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private BigDecimal price;
}