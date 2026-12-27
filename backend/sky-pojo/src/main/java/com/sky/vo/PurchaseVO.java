package com.sky.vo;

import com.sky.entity.PurchaseDetail;
//import io.swagger.annotations.ApiModel;
//import io.swagger.annotations.ApiModelProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
//@ApiModel(description = "采购单返回VO")
public class PurchaseVO {

//    @ApiModelProperty("采购单id")
    private Long id;

//    @ApiModelProperty("供应商id")
    private Long supplierId;

//    @ApiModelProperty("采购时间")
//    private LocalDateTime purchaseTime;

//    @ApiModelProperty("总金额")
    private BigDecimal totalAmount;

//    @ApiModelProperty("备注")
    private String remark;

//    @ApiModelProperty("采购单状态：0待审核，1审核通过，2审核驳回")
    private Integer status;

//    @ApiModelProperty("创建人ID")
    private Long createUser;

//    @ApiModelProperty("创建时间")
    private LocalDateTime createTime;

//    @ApiModelProperty("采购明细列表")
    private List<PurchaseDetail> purchaseDetailList;


}