-- P1-10 仅在应用库执行一次。先备份，暂停旧版写入，建表后再同时切换各实例。
-- 每个范围只需保留最后一次失效请求。新一代同时淘汰此前所有旧缓存。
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

-- 告警后人工恢复示例。确认 Redis 正常，将占位值换成核对过的当前批次，避免误操作新任务。
-- SELECT scope,generation,state,attempts,next_retry_at,last_error FROM cache_invalidation_task;
-- UPDATE cache_invalidation_task SET state='PENDING', attempts=0, next_retry_at=NOW(3)
-- WHERE scope='SUPPLIER' AND generation='待核对的批次' AND state='FAILED';
