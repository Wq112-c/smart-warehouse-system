-- 仅供全新的本地演示库。先在同一数据库执行 schema.sql。
-- 所有名称、编号、地址和登录标识均为演示值，请勿用于联系或发送短信。
-- 使用 MySQL 客户端执行全文件。辅助过程保证任意一条写入失败时整批回滚。
SET NAMES utf8mb4;
DELIMITER //
CREATE PROCEDURE seed_warehouse_demo_once()
SQL SECURITY INVOKER
seed: BEGIN
    DECLARE admin_pwd CHAR(16);
    DECLARE client_pwd CHAR(16);
    DECLARE staff_pwd CHAR(16);
    DECLARE ts DATETIME DEFAULT CURRENT_TIMESTAMP;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    START TRANSACTION;
    IF EXISTS (SELECT 1 FROM `user`) OR EXISTS (SELECT 1 FROM user_role)
        OR EXISTS (SELECT 1 FROM sys_role) OR EXISTS (SELECT 1 FROM role_perm)
        OR EXISTS (SELECT 1 FROM permission) OR EXISTS (SELECT 1 FROM supplier)
        OR EXISTS (SELECT 1 FROM material) OR EXISTS (SELECT 1 FROM shopping_cart)
        OR EXISTS (SELECT 1 FROM user_orders) OR EXISTS (SELECT 1 FROM user_order_detail)
        OR EXISTS (SELECT 1 FROM purchase) OR EXISTS (SELECT 1 FROM purchase_detail)
        OR EXISTS (SELECT 1 FROM stock) OR EXISTS (SELECT 1 FROM stock_record)
        OR EXISTS (SELECT 1 FROM user_order_request) OR EXISTS (SELECT 1 FROM ai_chat_log) THEN
        ROLLBACK;
        SELECT 'Skipped: demo data requires an empty database. No rows changed.' AS result;
        LEAVE seed;
    END IF;

    INSERT INTO sys_role (id, role_name) VALUES (1, '管理员'), (2, '普通用户'), (3, '仓库员');
    INSERT INTO permission (id, perm_key, perm_name) VALUES
        (1,  'user:profile',         '维护个人资料'),
        (2,  'home:statistics',      '首页统计'),
        (3,  'supplier:query',       '查询供应商'),
        (4,  'supplier:add',         '新增供应商'),
        (5,  'supplier:update',      '修改供应商'),
        (6,  'supplier:delete',      '删除供应商'),
        (7,  'logistics:query',      '查询物料'),
        (8,  'logistics:add',        '新增物料'),
        (9,  'logistics:update',     '修改物料'),
        (10, 'logistics:delete',     '删除物料'),
        (11, 'userorder:add',        '创建和确认订单'),
        (12, 'userorder:query',      '查询用户订单'),
        (13, 'order:listAll',        '查看全部订单'),
        (14, 'stock:query',          '查询库存'),
        (15, 'stock:record',         '查看库存流水'),
        (16, 'stock:in',             '入库'),
        (17, 'stock:out',            '出库'),
        (18, 'purchase:query',       '查询采购单'),
        (19, 'purchase:submitAudit', '提交采购审核'),
        (20, 'purchase:audit',       '审核采购单'),
        (21, 'purchase:stat',        '查看采购统计'),
        (22, 'ai:chat',              '使用 AI 助手'),
        (23, 'ai:evaluate',          '运行 AI 评测'),
        (24, 'cart:manage',          '管理个人购物车');

    INSERT INTO role_perm (role_id, perm_id) SELECT 1, id FROM permission;
    INSERT INTO role_perm (role_id, perm_id)
        SELECT 2, id FROM permission WHERE perm_key IN (
            'user:profile', 'home:statistics', 'supplier:query', 'logistics:query',
            'userorder:add', 'userorder:query', 'purchase:query', 'purchase:submitAudit',
            'ai:chat', 'cart:manage'
        );
    INSERT INTO role_perm (role_id, perm_id)
        SELECT 3, id FROM permission WHERE perm_key IN (
            'user:profile', 'home:statistics', 'userorder:query', 'order:listAll',
            'stock:query', 'stock:record', 'stock:in', 'stock:out', 'ai:chat'
        );

    -- 兼容当前 UserServiceImpl.login 的密码格式，不写入固定口令。
    SET admin_pwd = HEX(RANDOM_BYTES(8));
    SET client_pwd = HEX(RANDOM_BYTES(8));
    SET staff_pwd = HEX(RANDOM_BYTES(8));
    INSERT INTO `user`
        (id, name, phone, password, status, consignee, address, create_time, update_time, create_user, update_user)
    VALUES
        (1, '演示管理员', '14000000001', MD5(admin_pwd), 1, NULL, NULL, ts, ts, 1, 1),
        (2, '普通用户',   '14000000002', MD5(client_pwd), 1, '演示客户', '示例园区 A 库', ts, ts, 1, 1),
        (3, '演示仓库员', '14000000003', MD5(staff_pwd), 1, NULL, NULL, ts, ts, 1, 1);
    INSERT INTO user_role (user_id, role_id) VALUES (1, 1), (2, 2), (3, 3);

    INSERT INTO supplier
        (id, supplier_name, contact_person, phone, address, status, create_time, update_time, create_user, update_user)
    VALUES
        (1, '示例劳保用品厂', '演示采购组', '14000000011', '示例园区一号楼', 1, ts, ts, 1, 1),
        (2, '示例包装材料厂', '演示包装组', '14000000012', '示例园区二号楼', 1, ts, ts, 1, 1);
    INSERT INTO material
        (id, material_name, category_id, spec, unit, unit_price, safe_qty, status, create_user, update_user, create_time, update_time)
    VALUES
        (1, '防滑手套', 1, 'L', '双', 6.50, 10, 1, 1, 1, ts, ts),
        (2, '护目镜', 1, '透明', '副', 12.00, 5, 1, 1, 1, ts, ts),
        (3, '封箱胶带', 2, '48 mm', '卷', 3.20, 8, 1, 1, 1, ts, ts),
        (4, '周转箱', 2, '30 L', '个', 25.00, 3, 1, 1, 1, ts, ts);

    -- 普通用户有 1 张待入库订单，管理员另有 1 张已完成订单。
    INSERT INTO user_orders
        (id, order_number, user_id, total_amount, status, consignee, phone, address,
         remark, create_time, update_time, create_user, update_user, supplier_id)
    VALUES
        (1, 'DEMO-0001', 2, 25.00, 1, '演示客户', '14000000002', '示例园区 A 库',
         '可用于演示审核入库', ts, ts, 2, 2, 1),
        (2, 'DEMO-0002', 1, 9.60, 5, '演示管理组', '14000000001', '示例园区 B 库',
         '已完成出入库', ts - INTERVAL 1 DAY, ts, 1, 3, 2);
    INSERT INTO user_order_detail (order_id, material_id, num, price, subtotal, create_time, update_time)
    VALUES
        (1, 1, 2, 6.50, 13.00, ts, ts),
        (1, 2, 1, 12.00, 12.00, ts, ts),
        (2, 3, 3, 3.20, 9.60, ts - INTERVAL 1 DAY, ts);

    -- 采购统计与用户订单分开计算，示例采购单共 6 件、41 元。
    INSERT INTO purchase (id, supplier_id, total_amount, status, remark, create_time, create_user)
    VALUES (1, 2, 41.00, 0, '演示采购单', ts, 2);
    INSERT INTO purchase_detail (purchase_id, goods_id, goods_name, number, price, sub_total)
    VALUES (1, 3, '封箱胶带', 5, 3.20, 16.00), (1, 4, '周转箱', 1, 25.00, 25.00);

    -- 初始仅防滑手套低于安全库存。胶带出入库各 3 卷，净变化为零。
    INSERT INTO stock (goods_id, quantity, version, warn_num, create_time, update_time)
    VALUES (1, 8, 0, 10, ts - INTERVAL 2 DAY, ts),
           (2, 10, 0, 5, ts - INTERVAL 2 DAY, ts),
           (3, 20, 2, 8, ts - INTERVAL 2 DAY, ts),
           (4, 6, 0, 3, ts - INTERVAL 2 DAY, ts);
    INSERT INTO stock_record (goods_id, type, num, stock_before, stock_after, `operator`, remark, create_time)
    VALUES (1, 1, 8, 0, 8, '3', '演示期初入库', ts - INTERVAL 2 DAY),
           (2, 1, 10, 0, 10, '3', '演示期初入库', ts - INTERVAL 2 DAY),
           (3, 1, 20, 0, 20, '3', '演示期初入库', ts - INTERVAL 2 DAY),
           (4, 1, 6, 0, 6, '3', '演示期初入库', ts - INTERVAL 2 DAY),
           (3, 1, 3, 20, 23, '3', 'DEMO-0002 入库', ts - INTERVAL 2 HOUR),
           (3, 2, 3, 23, 20, '3', 'DEMO-0002 出库', ts - INTERVAL 1 HOUR);

    COMMIT;
    SELECT '管理员' AS role_name, '14000000001' AS phone, admin_pwd AS demo_password
    UNION ALL SELECT '普通用户', '14000000002', client_pwd
    UNION ALL SELECT '仓库员', '14000000003', staff_pwd;
END//
DELIMITER ;
CALL seed_warehouse_demo_once();
DROP PROCEDURE seed_warehouse_demo_once;
