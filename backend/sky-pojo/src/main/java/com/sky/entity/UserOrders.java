 package com.sky.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class UserOrders {
    public static final int STATUS_PENDING = 0;
    public static final int STATUS_PAID = 1;
    public static final int STATUS_INBOUND = 3;
    public static final int STATUS_COMPLETED = 5;

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 订单编号 */
    private String orderNumber;

    /** 下单用户id */
    private Long userId;

    /** 总金额 */
    private BigDecimal totalAmount;

    /** 0 待确认，1 已确认付款，3 已入库，5 已出库完成 */
    private Integer status;

    /** 收货人 */
    private String consignee;

    /** 手机号 */
    private String phone;

    /** 收货地址 */
    private String address;

    /** 备注 */
    private String remark;

    /** 创建人 */
    private Long createUser;

    /** 修改人 */
    private Long updateUser;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;

    /** 供应商 id */
    private Long supplierId;

}