package com.sky.cache;

import com.sky.vo.HomeStatisticsVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Component
@Slf4j
public class HomeStatisticsCache {
    private static final String VERSION_KEY = "home:statistics:version";
    private final RedisTemplate<String, Object> redis;

    public HomeStatisticsCache(RedisTemplate<String, Object> redis) {
        this.redis = redis;
    }

    public HomeStatisticsVO getOrLoad(Supplier<HomeStatisticsVO> loader) {
        // 查询途中发生变更时，旧结果只能写回旧版本。跨天后重新计算今日订单数。
        Object version = redis.opsForValue().get(VERSION_KEY);
        String key = "home:statistics:" + LocalDate.now() + ":" + version;
        HomeStatisticsVO cached = (HomeStatisticsVO) redis.opsForValue().get(key);
        if (cached != null) {
            return cached;
        }
        HomeStatisticsVO result = loader.get();
        redis.opsForValue().set(key, result, 5, TimeUnit.MINUTES);
        return result;
    }

    public void invalidate() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            changeVersion();
            return;
        }
        // 多条订单明细共享一个事务，只在提交后刷新一次。
        if (TransactionSynchronizationManager.getSynchronizations().stream()
                .noneMatch(RefreshAfterCommit.class::isInstance)) {
            TransactionSynchronizationManager.registerSynchronization(new RefreshAfterCommit());
        }
    }

    private class RefreshAfterCommit implements TransactionSynchronization {
        @Override
        public void afterCommit() {
            changeVersion();
        }
    }

    private void changeVersion() {
        try {
            redis.opsForValue().set(VERSION_KEY, UUID.randomUUID().toString());
        } catch (DataAccessException ex) {
            // 数据已提交，避免向调用方误报写入失败。旧缓存会在五分钟内过期。
            log.warn("首页统计缓存刷新失败", ex);
        }
    }
}
