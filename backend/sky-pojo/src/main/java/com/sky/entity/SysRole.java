package com.sky.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 角色实体类
 */
@Data
@TableName("sys_role") // 对应数据库表名
public class SysRole implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 角色ID
     * 使用 @TableId 注解标识主键，IdType.AUTO 表示数据库自增
     * （如果你的主键是雪花算法生成的，请改成 IdType.ASSIGN_ID）
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 角色名称 (如：管理员、普通用户、仓库员)
     */
    private String roleName;

}
