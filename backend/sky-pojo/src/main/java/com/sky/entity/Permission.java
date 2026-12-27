package com.sky.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 权限实体类
 */
@Data
@TableName("permission") // 对应数据库表名
public class Permission implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 权限ID
     * 自增主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 权限标识符 (如：purchase:audit, stock:in 等)
     * 前端路由和按钮级别鉴权主要认这个字段
     */
    private String permKey;

    /**
     * 权限名称 (如：采购单审核、商品入库 等)
     */
    private String permName;

}