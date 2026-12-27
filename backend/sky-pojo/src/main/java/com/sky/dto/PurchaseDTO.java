package com.sky.dto;

//import io.swagger.annotations.ApiModel;
//import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Data
//@ApiModel("采购单DTO")
public class PurchaseDTO {

//    @ApiModelProperty("采购单ID，新增不用传，修改才传")
    private Long id;

//    @ApiModelProperty("供应商ID")
    private Long supplierId;

//    @ApiModelProperty("采购总金额")
    private BigDecimal totalAmount;

//    @ApiModelProperty("备注")
    private String remark;

//    @ApiModelProperty("采购明细列表")
    private List<PurchaseDetailDTO> purchaseDetailList;
}