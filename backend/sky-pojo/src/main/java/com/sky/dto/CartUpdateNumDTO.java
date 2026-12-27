package com.sky.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.sky.json.QuantityDeserializer;

import lombok.Data;

@Data
public class CartUpdateNumDTO {
    private Long cartId;
    @JsonDeserialize(using = QuantityDeserializer.class)
    private Integer num;
}