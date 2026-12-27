package com.sky.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SupplierVO implements Serializable {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    // 供应商名称
    private String supplierName;

    // 联系人
    private String contactPerson;

    // 联系电话
    private String phone;

    // 地址
    private String address;

    // 状态：0 禁用，1 启用
    private Integer status;

    // 创建时间
    private LocalDateTime createTime;

    // 更新时间
    private LocalDateTime updateTime;

    // 创建人
    private Long createUser;

    // 修改人
    private Long updateUser;
}