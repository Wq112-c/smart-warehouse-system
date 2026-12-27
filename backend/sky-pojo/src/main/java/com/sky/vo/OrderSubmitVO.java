package com.sky.vo;

//import io.swagger.annotations.ApiModel;
//import io.swagger.annotations.ApiModelProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
//@ApiModel("订单提交返回VO")
public class OrderSubmitVO {

//    @ApiModelProperty("订单id（订单主表主键）")
    private Long id;

//    @ApiModelProperty("订单号")
    private String orderNumber;

//    @ApiModelProperty("订单总金额")
    private BigDecimal orderAmount;
}