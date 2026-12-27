package com.sky.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("user_order_detail")
public class UserOrderDetail {
    private Long id;
    private Long orderId;
    private Long materialId;
    private Integer num;
    private BigDecimal price;
    private BigDecimal subtotal;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}