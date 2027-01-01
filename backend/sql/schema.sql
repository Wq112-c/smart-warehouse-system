-- MySQL 8.0 / InnoDB. Run against a NEW, empty database selected by the caller.
-- 不切换数据库、不删除旧表；已有同名表时应停止，检查当前库名。
SET NAMES utf8mb4;

-- 账号与 RBAC。注册时 username 可以为空，按 phone 登录。
CREATE TABLE `user` (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(255),
    name VARCHAR(255),
    password VARCHAR(255),
    phone VARCHAR(20),
    sex VARCHAR(10),
    create_time DATETIME,
    update_time DATETIME,
    create_user BIGINT,
    update_user BIGINT,
    status TINYINT,
    consignee VARCHAR(50),
    address VARCHAR(255),
    PRIMARY KEY (id),
    KEY idx_user_phone (phone)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_role (
    id BIGINT NOT NULL AUTO_INCREMENT,
    role_name VARCHAR(50) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE permission (
    id BIGINT NOT NULL AUTO_INCREMENT,
    perm_key VARCHAR(100) NOT NULL,
    perm_name VARCHAR(100),
    PRIMARY KEY (id),
    UNIQUE KEY uk_permission_key (perm_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE user_role (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT,
    role_id BIGINT,
    PRIMARY KEY (id),
    KEY idx_user_role_user (user_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE role_perm (
    id BIGINT NOT NULL AUTO_INCREMENT,
    role_id BIGINT NOT NULL,
    perm_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_perm (role_id, perm_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 供应商、物料与个人购物车
CREATE TABLE supplier (
    id BIGINT NOT NULL AUTO_INCREMENT,
    supplier_name VARCHAR(255) NOT NULL,
    contact_person VARCHAR(255),
    phone VARCHAR(50),
    address VARCHAR(255),
    status INT DEFAULT 1,
    create_time DATETIME,
    update_time DATETIME,
    create_user BIGINT,
    update_user BIGINT,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE material (
    id BIGINT NOT NULL AUTO_INCREMENT,
    material_name VARCHAR(255) NOT NULL,
    category_id BIGINT,
    spec VARCHAR(255),
    unit VARCHAR(32),
    unit_price DECIMAL(10,2),
    safe_qty INT DEFAULT 0,
    status TINYINT DEFAULT 1,
    remark VARCHAR(500),
    create_user BIGINT,
    update_user BIGINT,
    create_time DATETIME,
    update_time DATETIME,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE shopping_cart (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    material_id BIGINT NOT NULL,
    num INT NOT NULL,
    price DECIMAL(10,2) NOT NULL,
    create_time DATETIME,
    update_time DATETIME,
    version INT NOT NULL DEFAULT 0 COMMENT '购物车乐观锁版本',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cart_user_material (user_id, material_id),
    CONSTRAINT chk_cart_num_positive CHECK (num > 0) ENFORCED
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 用户下单。订单明细的 order_id 指向主键 id，不是业务编号 order_number。
CREATE TABLE user_orders (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_number VARCHAR(64) NOT NULL,
    user_id BIGINT NOT NULL,
    total_amount DECIMAL(12,2) NOT NULL,
    status TINYINT COMMENT '0 待确认，1 已付款待入库，3 已入库，5 已出库',
    consignee VARCHAR(50) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    address VARCHAR(255) NOT NULL,
    remark VARCHAR(500),
    create_time DATETIME NOT NULL,
    update_time DATETIME NOT NULL,
    create_user BIGINT NOT NULL,
    update_user BIGINT NOT NULL,
    supplier_id BIGINT,
    PRIMARY KEY (id),
    UNIQUE KEY order_number (order_number),
    KEY idx_orders_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE user_order_detail (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    material_id BIGINT NOT NULL,
    num INT NOT NULL,
    price DECIMAL(10,2) NOT NULL,
    subtotal DECIMAL(10,2),
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_order_id (order_id),
    KEY idx_material_id (material_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 独立采购业务。goods_id 对应 material.id。
CREATE TABLE purchase (
    id BIGINT NOT NULL AUTO_INCREMENT,
    supplier_id BIGINT NOT NULL,
    total_amount DECIMAL(12,2) NOT NULL,
    status TINYINT NOT NULL COMMENT '0 待审核，1 通过，2 驳回',
    remark VARCHAR(500),
    create_time DATETIME NOT NULL,
    create_user BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_purchase_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE purchase_detail (
    id BIGINT NOT NULL AUTO_INCREMENT,
    purchase_id BIGINT NOT NULL,
    goods_id BIGINT NOT NULL,
    goods_name VARCHAR(255) NOT NULL,
    number INT NOT NULL,
    price DECIMAL(12,2) NOT NULL,
    sub_total DECIMAL(12,2) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_purchase_detail_order (purchase_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 库存与流水。version 是乐观锁版本号。
CREATE TABLE stock (
    id BIGINT NOT NULL AUTO_INCREMENT,
    goods_id BIGINT NOT NULL,
    quantity INT NOT NULL,
    version INT NOT NULL DEFAULT 0,
    warn_num BIGINT,
    create_time DATETIME NOT NULL,
    update_time DATETIME NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_stock_goods (goods_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE stock_record (
    id BIGINT NOT NULL AUTO_INCREMENT,
    goods_id BIGINT NOT NULL,
    type TINYINT NOT NULL COMMENT '1 入库，2 出库',
    num INT NOT NULL,
    stock_before INT NOT NULL,
    stock_after INT NOT NULL,
    `operator` VARCHAR(100) NOT NULL,
    remark VARCHAR(500),
    create_time DATETIME NOT NULL,
    PRIMARY KEY (id),
    KEY idx_record_goods_time (goods_id, create_time),
    business_source VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '业务来源',
    business_no VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '业务单号',
    line_no INT UNSIGNED NULL COMMENT '业务明细行号',
    UNIQUE KEY uk_stock_record_business (business_source, business_no, line_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 可选 AI 模块。演示数据不含任何对话。
CREATE TABLE ai_chat_log (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    session_id VARCHAR(64) NOT NULL,
    `role` VARCHAR(20) NOT NULL,
    content TEXT,
    tool_name VARCHAR(100),
    tool_args TEXT,
    tool_result TEXT,
    model VARCHAR(100),
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_ai_log_session (session_id),
    KEY idx_ai_log_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 提交请求与订单的对应关系，供超时重试使用。
CREATE TABLE user_order_request (
    user_id BIGINT NOT NULL COMMENT '登录用户 ID',
    request_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '客户端本次提交标识',
    request_hash BINARY(32) NOT NULL COMMENT '供应商、物料数量、购物车行及备注的 SHA-256',
    order_id BIGINT NULL COMMENT '原事务内回填的订单 ID',
    PRIMARY KEY (user_id, request_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='下单请求与成交订单的对应关系';

-- 三个缓存范围均需要初始版本，空库也要执行。
CREATE TABLE cache_invalidation_task (
    scope VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    generation CHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '本批次的唯一命名空间',
    state ENUM('PENDING','DONE','FAILED') NOT NULL,
    attempts INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当前批次连续失败次数',
    next_retry_at DATETIME(3) NULL,
    last_error VARCHAR(255) NULL,
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (scope)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='按范围合并的缓存失效任务与读缓存开关';

INSERT INTO cache_invalidation_task(scope, generation, state)
VALUES ('SUPPLIER', REPLACE(UUID(),'-',''), 'DONE'),
       ('MATERIAL', REPLACE(UUID(),'-',''), 'DONE'),
       ('HOME', REPLACE(UUID(),'-',''), 'DONE');
