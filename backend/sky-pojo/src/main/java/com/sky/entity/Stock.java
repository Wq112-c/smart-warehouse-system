package com.sky.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("stock")
public class Stock {
    @TableId
    private Long id;
    private Long goodsId;
    private Integer quantity;
    private Integer version;
    private Integer warnNum;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    // 新增：物料名称（数据库不存在，只用来接收联表结果）
    @TableField(exist = false)
    private String materialName;
}