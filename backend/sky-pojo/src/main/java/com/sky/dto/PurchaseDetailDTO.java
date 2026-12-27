package com.sky.dto;

//import io.swagger.annotations.ApiModel;
//import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import java.math.BigDecimal;

@Data
//@ApiModel("采购明细DTO")
public class PurchaseDetailDTO {

//    @ApiModelProperty("商品id")
    private Long goodsId;

//    @ApiModelProperty("商品名称")
    private String goodsName;

//    @ApiModelProperty("采购数量")
    private Integer number;

//    @ApiModelProperty("商品单价")
    private BigDecimal price;

//    @ApiModelProperty("小计金额")
    private BigDecimal subTotal;
}