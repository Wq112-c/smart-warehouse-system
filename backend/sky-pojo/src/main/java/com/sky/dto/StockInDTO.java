package com.sky.dto;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.sky.json.QuantityDeserializer;
import lombok.Data;

import java.io.IOException;

@Data
public class StockInDTO {
    /** 手工单号。只在新操作时生成，重试时保持不变。 */
    private String requestId;
    /** 商品ID */
    @JsonDeserialize(using = GoodsIdDeserializer.class)
    private Long goodsId;
    /** 操作数量（入库正数，出库正数，service内部区分） */
    @JsonDeserialize(using = QuantityDeserializer.class)
    private Integer quantity;
    /** 备注，可空 */
    private String remark;

    // 允许数字和长整型字符串，但不能让 Jackson 把 1.5 截断为物料 1。
    public static class GoodsIdDeserializer extends JsonDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (parser.hasToken(JsonToken.VALUE_NUMBER_FLOAT)) {
                throw context.weirdNumberException(parser.getNumberValue(), Long.class, "物料ID必须为整数");
            }
            return context.readValue(parser, Long.class);
        }
    }
}
