package com.sky.constant;

/**
 * 状态常量，启用或者禁用
 */
public class StatusConstant {

    //启用
    public static final Integer ENABLE = 1;

    //禁用
    public static final Integer DISABLE = 0;

    //订单状态
    /**
     * 待审核
     */
    public static final Integer ORDER_PENDING_AUDIT = 0;
    /**
     * 待付款
     */
    public static final Integer ORDER_PENDING_PAYMENT = 1;
    /**
     * 已付款
     */
    public static final Integer ORDER_PAID = 2;
    /**
     * 已取消
     */
    public static final Integer ORDER_CANCELLED = 3;
    /**
     * 已完成
     */
    public static final Integer ORDER_COMPLETED = 4;
    /**
     * 已退款
     */
    public static final Integer ORDER_REFUNDED = 5;

    //采购订单状态
    /**
     * 待审核
     */
    public static final Integer PURCHASE_PENDING_AUDIT = 0;
    /**
     * 审核通过
     */
    public static final Integer PURCHASE_AUDIT_PASS = 1;
    /**
     * 审核驳回
     */
    public static final Integer PURCHASE_AUDIT_REJECT = 2;
}
