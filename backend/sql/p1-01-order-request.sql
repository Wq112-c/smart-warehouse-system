-- P1-01 在目标库执行一次，再上线新的下单接口和前端。无需回填或修改历史订单。
-- 同一事务内先占用请求键，再保存订单和明细，最后回填 order_id。
-- 未提交的占位对其他请求不可见，失败时随事务回滚。成功记录须与订单一同保留。
CREATE TABLE user_order_request (
    user_id BIGINT NOT NULL COMMENT '登录用户 ID',
    request_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '客户端本次提交标识',
    request_hash BINARY(32) NOT NULL COMMENT '供应商、物料数量、购物车行及备注的 SHA-256',
    order_id BIGINT NULL COMMENT '原事务内回填的订单 ID',
    PRIMARY KEY (user_id, request_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='下单请求与成交订单的对应关系';
