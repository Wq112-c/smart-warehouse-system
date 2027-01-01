-- P1-10 回退。先停止新版全部应用实例及任务调度，备份该表并核对后再执行。
-- 仅在三行任务均已完成时归档，不删除记录。旧代码恢复前还需清理旧版固定缓存，见部署说明。
DELIMITER $$
CREATE PROCEDURE p110_archive_cache_tasks()
SQL SECURITY INVOKER
BEGIN
    IF (SELECT COUNT(*) FROM cache_invalidation_task WHERE state='DONE') <> 3
        OR EXISTS (SELECT 1 FROM cache_invalidation_task WHERE state <> 'DONE') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'P1-10 pending or failed tasks, rollback stopped';
    END IF;
    RENAME TABLE cache_invalidation_task TO cache_invalidation_task_p110_archive;
END$$
DELIMITER ;
CALL p110_archive_cache_tasks();
DROP PROCEDURE p110_archive_cache_tasks;
