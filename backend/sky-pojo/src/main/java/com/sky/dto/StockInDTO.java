package com.sky.dto;

import lombok.Data;

@Data
public class StockInDTO {
    /** 商品ID */
    private Long goodsId;
    /** 操作数量（入库正数，出库正数，service内部区分） */
    private Integer quantity;
    /** 备注，可空 */
    private String remark;
}
