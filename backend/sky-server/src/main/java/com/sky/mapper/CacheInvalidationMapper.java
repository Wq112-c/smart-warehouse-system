package com.sky.mapper;

import lombok.Data;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface CacheInvalidationMapper {
    enum Scope { SUPPLIER, MATERIAL, HOME }

    @Data
    class Task {
        private Scope scope;
        private String generation;
        private int attempts;
    }

    // 同一范围的新批次覆盖旧任务，任何旧批次的回执都不能修改新任务。
    @Insert("INSERT INTO cache_invalidation_task(scope,generation,state,next_retry_at) "
            + "VALUES(#{scope},#{generation},'PENDING',NOW(3)) ON DUPLICATE KEY UPDATE "
            + "generation=#{generation},state='PENDING',attempts=0,next_retry_at=NOW(3),last_error=NULL")
    int stage(Task task);

    @Select("SELECT generation FROM cache_invalidation_task WHERE scope=#{scope} AND state='DONE'")
    String readyGeneration(@Param("scope") Scope scope);

    @Select("SELECT scope,generation,attempts FROM cache_invalidation_task "
            + "WHERE state='PENDING' AND next_retry_at<=NOW(3) ORDER BY next_retry_at LIMIT 3")
    List<Task> due();

    String CURRENT = " WHERE scope=#{task.scope} AND generation=#{task.generation} "
            + "AND attempts=#{task.attempts} AND state='PENDING'";

    @Update("UPDATE cache_invalidation_task SET state='DONE',next_retry_at=NULL,last_error=NULL" + CURRENT)
    int complete(@Param("task") Task task);

    @Update("UPDATE cache_invalidation_task SET attempts=attempts+1,last_error=#{error}, "
            + "state=IF(#{delay}=0,'FAILED','PENDING'), "
            + "next_retry_at=IF(#{delay}=0,NULL,TIMESTAMPADD(SECOND,#{delay},NOW(3)))" + CURRENT)
    int fail(@Param("task") Task task, @Param("error") String error, @Param("delay") int delay);
}
