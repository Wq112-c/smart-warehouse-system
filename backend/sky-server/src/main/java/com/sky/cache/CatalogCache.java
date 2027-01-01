package com.sky.cache;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sky.mapper.CacheInvalidationMapper;
import com.sky.mapper.CacheInvalidationMapper.Scope;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

@Slf4j
@Component
public class CatalogCache {
    private final CacheInvalidationMapper tasks;
    private final CacheStore store;
    private final CacheInvalidationService invalidation;
    // 使用明确的泛型类型读写，不让 Redis 数据指定 Java 类型。
    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    public CatalogCache(CacheInvalidationMapper tasks, CacheStore store, CacheInvalidationService invalidation) {
        this.tasks = tasks;
        this.store = store;
        this.invalidation = invalidation;
    }

    public void invalidate(Scope scope) {
        invalidation.invalidate(scope);
    }

    public <T> T getOrLoad(Scope scope, String suffix, int ttl, TypeReference<T> type, Supplier<T> loader) {
        // 避免把未提交的数据或旧事务快照带入共享缓存。
        if (TransactionSynchronizationManager.isActualTransactionActive()) return loader.get();
        String key = null;
        try {
            // 每次用主键检查当前批次。待补偿、人工恢复中及缺行时均绕过 Redis，跨实例生效。
            String generation = tasks.readyGeneration(scope);
            if (generation != null) {
                String version = store.version(scope, generation);
                key = CacheStore.prefix(scope, generation) + version + ":" + suffix;
                String data = store.get(key);
                if (data != null) {
                    T hit = json.readValue(data, type);
                    if (hit != null) return hit;
                }
            }
        } catch (Exception ex) {
            log.warn("读取缓存失败，降级查库 scope={}", scope, ex);
            key = null;
        }
        // 数据库异常必须交给原业务处理，不能被缓存降级误捕获或触发第二次查询。
        T result = loader.get();
        if (key != null && result != null) {
            try {
                // 固定使用读库前得到的键。并发写入已切换批次时，本次结果只能进入旧键。
                long seconds = ttl + ThreadLocalRandom.current().nextInt(ttl / 5 + 1);
                store.put(key, json.writeValueAsString(result), seconds);
            } catch (Exception ex) {
                log.warn("缓存回填失败，返回数据库结果 scope={}", scope, ex);
            }
        }
        return result;
    }
}
