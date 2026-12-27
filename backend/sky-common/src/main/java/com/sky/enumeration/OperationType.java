package com.sky.enumeration;

/**
 * 数据库操作类型
 */
public enum OperationType {

    /**
     * 更新操作  @AutoFill(OperationType.INSERT) → 切面知道这是新增方法，自动填充：createTime、createUser、updateTime、updateUser
     */
    UPDATE,

    /**
     * 插入操作  @AutoFill(OperationType.INSERT) → 切面知道这是新增方法，自动填充：createTime、createUser、updateTime、updateUser
     */
    INSERT

}
