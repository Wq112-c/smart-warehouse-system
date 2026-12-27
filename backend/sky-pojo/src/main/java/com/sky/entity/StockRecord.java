package com.sky.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

//出入库流水
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockRecord {
    private Long id;
    private Long goodsId;
    private Integer type;        //1入库 2出库
    private Integer num;         //操作数量
    private Integer stockBefore; //操作前库存
    private Integer stockAfter;  //操作后库存
    private String operator;     //操作人 warehouse staff
    private String remark;       //✅新增备注字段
    private LocalDateTime createTime;
}