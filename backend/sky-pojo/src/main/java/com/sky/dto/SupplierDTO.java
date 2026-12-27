package com.sky.dto;


import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

@Data
public class SupplierDTO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;
    private String supplierName;    // 供应商名称
    private String contactPerson;   // 联系人
    private String phone;           // 手机号
    private String address;         // 地址
    private Integer status;


}
