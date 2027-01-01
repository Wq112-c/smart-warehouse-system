-- P1-03 增量迁移，MySQL 8.0.16+、InnoDB。在目标库中用 mysql 客户端整文件执行。
-- 先备份并停写（包括结算），在独立连接中执行，不要使用 --force。
-- 失败请断开连接释放表锁，先核对当前表名、结构和报错，保留中间表供复核。
-- 不要让旧后端在迁移后继续写入。检查成功后部署配套前后端，再恢复写入。
SET SESSION information_schema_stats_expiry = 0;

-- 历史重复组清单。数量按组求和，超过有符号 INT 的组必须先人工核对。
SELECT user_id, material_id, COUNT(*) AS row_count, SUM(num) AS total_num,
       SUM(num) > 2147483647 AS overflowed, COUNT(DISTINCT price) AS price_count
FROM shopping_cart GROUP BY user_id, material_id HAVING COUNT(*) > 1;

DELIMITER $$
CREATE PROCEDURE p103_cart_prepare()
SQL SECURITY INVOKER
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = DATABASE()
               AND table_name IN ('shopping_cart_p103_new', 'shopping_cart_p103_before', 'shopping_cart_p103_after'))
       OR (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE()
           AND table_name = 'shopping_cart') <> 7
       OR NOT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = DATABASE()
                      AND table_name = 'shopping_cart' AND engine = 'InnoDB')
       -- ON DUPLICATE KEY 可命中任意唯一索引，其他业务唯一键可能让加购更新到不同用户的行。
       OR EXISTS (SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE()
                  AND table_name = 'shopping_cart' AND non_unique = 0 AND index_name <> 'PRIMARY')
       OR (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE()
           AND table_name = 'shopping_cart' AND column_name IN ('user_id', 'material_id', 'num', 'price')
           AND is_nullable = 'NO') <> 4
       OR EXISTS (SELECT 1 FROM information_schema.triggers WHERE trigger_schema = DATABASE()
                  AND event_object_table = 'shopping_cart')
       OR EXISTS (SELECT 1 FROM information_schema.key_column_usage
                  WHERE (table_schema = DATABASE() AND table_name = 'shopping_cart' AND referenced_table_name IS NOT NULL)
                     OR (referenced_table_schema = DATABASE() AND referenced_table_name = 'shopping_cart')) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'P1-03 unexpected schema, foreign key, trigger or migration already present';
    END IF;
    IF EXISTS (SELECT 1 FROM shopping_cart WHERE num <= 0 OR price < 0)
       OR EXISTS (SELECT 1 FROM shopping_cart GROUP BY user_id, material_id HAVING SUM(num) > 2147483647) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'P1-03 invalid quantity, negative price or quantity overflow';
    END IF;
    -- 保留自增高水位，避免空表、已删除行或被合并行的旧 ID 被复用。
    SELECT COALESCE(AUTO_INCREMENT, 1) INTO @p103_next FROM information_schema.tables
    WHERE table_schema = DATABASE() AND table_name = 'shopping_cart';
    CREATE TABLE shopping_cart_p103_new LIKE shopping_cart;
    ALTER TABLE shopping_cart_p103_new
        ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT '购物车乐观锁版本',
        ADD UNIQUE KEY uk_cart_user_material (user_id, material_id),
        ADD CONSTRAINT chk_cart_num_positive CHECK (num > 0) ENFORCED;
    SET @p103_ddl = CONCAT('ALTER TABLE shopping_cart_p103_new AUTO_INCREMENT = ', @p103_next);
    PREPARE p103_seq FROM @p103_ddl;
    EXECUTE p103_seq;
    DEALLOCATE PREPARE p103_seq;
END$$

CREATE PROCEDURE p103_cart_switch()
SQL SECURITY INVOKER
BEGIN
    IF EXISTS (SELECT 1 FROM shopping_cart GROUP BY user_id, material_id
               HAVING MIN(num) <= 0 OR MIN(price) < 0 OR SUM(num) > 2147483647)
       OR (SELECT COALESCE(AUTO_INCREMENT, 1) FROM information_schema.tables
           WHERE table_schema = DATABASE() AND table_name = 'shopping_cart') <> @p103_next THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'P1-03 data changed or invalid, stop writes and review';
    END IF;
    -- 最早非空创建时间优先，同一时刻或时间全空时取最小 ID。保留该行的加入价。
    INSERT INTO shopping_cart_p103_new (id, user_id, material_id, num, price, create_time, update_time, version)
    SELECT id, user_id, material_id, total_num, price, first_time, last_time, 0
    FROM (
        SELECT id, user_id, material_id, price,
               SUM(num) OVER w AS total_num,
               MIN(create_time) OVER w AS first_time,
               MAX(update_time) OVER w AS last_time,
               ROW_NUMBER() OVER (PARTITION BY user_id, material_id
                                  ORDER BY create_time IS NULL, create_time, id) AS rn
        FROM shopping_cart
        WINDOW w AS (PARTITION BY user_id, material_id)
    ) AS ranked WHERE rn = 1;
    SELECT COUNT(DISTINCT user_id, material_id), COALESCE(SUM(num), 0)
      INTO @p103_groups, @p103_total FROM shopping_cart;
    IF (SELECT COUNT(*) <> @p103_groups OR COALESCE(SUM(num), 0) <> @p103_total
        FROM shopping_cart_p103_new) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'P1-03 total or row count mismatch';
    END IF;
    -- 单条原子改名，旧表完整保留，未执行 DELETE、TRUNCATE 或 DROP TABLE。
    RENAME TABLE shopping_cart TO shopping_cart_p103_before,
                 shopping_cart_p103_new TO shopping_cart;
END$$
DELIMITER ;

CALL p103_cart_prepare();
LOCK TABLES shopping_cart WRITE, shopping_cart_p103_new WRITE;
CALL p103_cart_switch();
UNLOCK TABLES;
DROP PROCEDURE p103_cart_switch;
DROP PROCEDURE p103_cart_prepare;

SHOW INDEX FROM shopping_cart;
SELECT COUNT(*) AS rows_after, COALESCE(SUM(num), 0) AS quantity_after FROM shopping_cart;
