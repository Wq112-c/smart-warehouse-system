-- P1-02 在目标库执行一次，先迁移再发布后端和库存页面。MySQL 8 / InnoDB。
-- 现有流水及订单审核继续使用 NULL，不回填、不更新历史流水。
-- 手工请求单次仅处理一种物料，统一使用 MANUAL、客户端 requestId 和行号 1。
-- 方向、操作人和数量不进入唯一键，同号变更这些内容时必须报冲突。
ALTER TABLE stock_record
    ADD COLUMN business_source VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '业务来源',
    ADD COLUMN business_no VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '业务单号',
    ADD COLUMN line_no INT UNSIGNED NULL COMMENT '业务明细行号',
    ADD UNIQUE KEY uk_stock_record_business (business_source, business_no, line_no);
