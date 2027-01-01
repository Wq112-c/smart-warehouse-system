-- P1-03 保守回滚。停写并备份新旧两张表，在独立 mysql 连接整文件执行，不要使用 --force。
-- 只允许新表仍与原始合并结果完全一致时切回。发现上线后写入则停止，不能直接覆盖新数据。
-- 检测失败应断开连接释放表锁，保持新版表在线；按说明先对账，再安排带数据的回退。
SET SESSION information_schema_stats_expiry = 0;
DELIMITER $$
CREATE PROCEDURE p103_cart_restore()
SQL SECURITY INVOKER
BEGIN
    SELECT COUNT(DISTINCT user_id, material_id) INTO @p103_groups FROM shopping_cart_p103_before;
    SELECT COUNT(*) INTO @p103_rows FROM shopping_cart;
    IF @p103_rows <> @p103_groups
       OR (SELECT COALESCE(AUTO_INCREMENT, 1) FROM information_schema.tables
           WHERE table_schema = DATABASE() AND table_name = 'shopping_cart') <>
          (SELECT COALESCE(AUTO_INCREMENT, 1) FROM information_schema.tables
           WHERE table_schema = DATABASE() AND table_name = 'shopping_cart_p103_before')
       OR EXISTS (
          SELECT 1 FROM (
            SELECT id, user_id, material_id, price,
                   SUM(num) OVER w AS total_num,
                   MIN(create_time) OVER w AS first_time,
                   MAX(update_time) OVER w AS last_time,
                   ROW_NUMBER() OVER (PARTITION BY user_id, material_id
                                      ORDER BY create_time IS NULL, create_time, id) AS rn
            FROM shopping_cart_p103_before
            WINDOW w AS (PARTITION BY user_id, material_id)
          ) AS original
          LEFT JOIN shopping_cart ON shopping_cart.id = original.id
          WHERE original.rn = 1 AND (shopping_cart.id IS NULL OR shopping_cart.version <> 0
              OR shopping_cart.user_id <> original.user_id OR shopping_cart.material_id <> original.material_id
              OR shopping_cart.num <> original.total_num OR shopping_cart.price <> original.price
              OR NOT (shopping_cart.create_time <=> original.first_time)
              OR NOT (shopping_cart.update_time <=> original.last_time))
       ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'P1-03 cart changed after migration, rollback stopped to protect writes';
    END IF;
    RENAME TABLE shopping_cart TO shopping_cart_p103_after,
                 shopping_cart_p103_before TO shopping_cart;
END$$
DELIMITER ;

LOCK TABLES shopping_cart WRITE, shopping_cart_p103_before WRITE;
CALL p103_cart_restore();
UNLOCK TABLES;
DROP PROCEDURE p103_cart_restore;
SHOW CREATE TABLE shopping_cart;
SELECT COUNT(*) AS restored_rows, COALESCE(SUM(num), 0) AS restored_quantity FROM shopping_cart;
