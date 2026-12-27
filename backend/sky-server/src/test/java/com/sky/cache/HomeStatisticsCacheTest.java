package com.sky.cache;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class HomeStatisticsCacheTest {
    @SuppressWarnings("unchecked")
    private final RedisTemplate<String, Object> redis = mock(RedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, Object> values = mock(ValueOperations.class);
    private final HomeStatisticsCache cache = new HomeStatisticsCache(redis);

    @Test
    void multipleLinesRefreshOnceAfterCommit() {
        when(redis.opsForValue()).thenReturn(values);
        TransactionSynchronizationManager.initSynchronization();
        try {
            cache.invalidate();
            cache.invalidate();
            List<TransactionSynchronization> syncs = TransactionSynchronizationManager.getSynchronizations();
            assertEquals(1, syncs.size());
            verifyNoInteractions(values);
            syncs.get(0).afterCommit();
            verify(values).set(anyString(), anyString());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void rollbackKeepsPreviousCache() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            cache.invalidate();
            TransactionSynchronizationManager.getSynchronizations().forEach(
                    callback -> callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
            verifyNoInteractions(redis);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void nonTransactionalWriteRefreshesImmediately() {
        when(redis.opsForValue()).thenReturn(values);
        cache.invalidate();
        verify(values).set(anyString(), anyString());
    }
}

