package com.sky.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.sky.json.QuantityDeserializer;

import lombok.Data;

@Data
public class CartUpdateNumDTO {
    private Long cartId;
    @JsonDeserialize(using = QuantityDeserializer.class)
    private Integer num;
    // 绝对数量修改必须携带列表读取到的原版本，禁止小数被截断成有效版本。
    @JsonDeserialize(using = QuantityDeserializer.class)
    private Integer version;
}