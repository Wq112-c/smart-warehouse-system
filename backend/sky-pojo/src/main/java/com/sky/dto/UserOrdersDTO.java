package com.sky.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.sky.entity.UserOrderDetailItem;
import lombok.Data;
import java.util.List;

@Data
public class UserOrdersDTO {
    // 下单客户 (销售时用)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long userId;

    // 👇 新加的：采购供应商 (采购时用)
    private Long supplierId;

    private String remark;

    private String consignee;
    private String phone;
    private String address;

    // 下单的一堆物料
    private List<UserOrderDetailItem> goodsList;;
}