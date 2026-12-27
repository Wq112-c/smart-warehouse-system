package com.sky.json;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;

/** 只限制订单和购物车数量，防止 Jackson 把小数截断后写入数据库。 */
public class QuantityDeserializer extends JsonDeserializer<Integer> {
    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        if (parser.hasToken(JsonToken.VALUE_NUMBER_FLOAT)) {
            throw context.weirdNumberException(parser.getNumberValue(), Integer.class, "数量必须为整数");
        }
        return context.readValue(parser, Integer.class);
    }
}
