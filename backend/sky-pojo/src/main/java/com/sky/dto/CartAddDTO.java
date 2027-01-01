package com.sky.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.sky.json.QuantityDeserializer;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class CartAddDTO {
    private Long materialId;
    @JsonDeserialize(using = QuantityDeserializer.class)
    private Integer num;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private BigDecimal price;
}