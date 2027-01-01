package com.sky.cache;

import com.sky.mapper.CacheInvalidationMapper;
import com.sky.mapper.CacheInvalidationMapper.Scope;
import com.sky.mapper.CacheInvalidationMapper.Task;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class HomeStatisticsCacheTest {
    private final CacheInvalidationMapper tasks = mock(CacheInvalidationMapper.class);
    private final CacheStore redis = mock(CacheStore.class);
    private final CacheInvalidationService service = new CacheInvalidationService(tasks, redis);
    private final HomeStatisticsCache cache = new HomeStatisticsCache(new CatalogCache(tasks, redis, service));

    @BeforeEach
    void start() {
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void stop() {
        TransactionSynchronizationManager.clearSynchronization();
        service.destroy();
    }

    @Test
    void multipleLinesRefreshOnceAfterCommit() {
        when(tasks.stage(any())).thenReturn(1);
        cache.invalidate();
        cache.invalidate();
        assertEquals(1, TransactionSynchronizationManager.getSynchronizations().size());
        TransactionSynchronization sync = TransactionSynchronizationManager.getSynchronizations().get(0);
        sync.beforeCommit(false);
        verify(tasks).stage(any());
        verifyNoInteractions(redis);
        sync.afterCommit();
        verify(redis, timeout(3000)).version(eq(Scope.HOME), anyString());
        verify(tasks, timeout(3000)).complete(any());
    }

    @Test
    void rollbackKeepsPreviousCache() {
        cache.invalidate();
        TransactionSynchronizationManager.getSynchronizations().forEach(
                callback -> callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verifyNoInteractions(redis, tasks);
    }

    @Test
    void stagingFailureStopsCommit() {
        cache.invalidate();
        assertThatThrownBy(() -> TransactionSynchronizationManager.getSynchronizations().get(0).beforeCommit(false))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(redis);
    }

    @Test
    void oldReceiptCannotCompleteNewGenerationWhenStoreFails() {
        Task task = new Task();
        task.setScope(Scope.HOME);
        task.setGeneration("old");
        task.setAttempts(7);
        when(redis.version(Scope.HOME, "old")).thenThrow(new IllegalStateException("offline"));
        service.process(task);
        verify(tasks).fail(eq(task), anyString(), eq(0));
        verify(tasks, never()).complete(any());
    }
}
