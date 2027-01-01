package com.sky.cache;

import com.sky.mapper.CacheInvalidationMapper;
import com.sky.mapper.CacheInvalidationMapper.Scope;
import com.sky.mapper.CacheInvalidationMapper.Task;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class CacheInvalidationService implements DisposableBean {
    private static final int MAX_FAILURES = 8;
    private final CacheInvalidationMapper tasks;
    private final CacheStore store;
    // 队列有界，真实任务保存在 MySQL。线程池繁忙时由定时扫描接管。
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(16), job -> new Thread(job, "cache-invalidation"));

    public CacheInvalidationService(CacheInvalidationMapper tasks, CacheStore store) {
        this.tasks = tasks;
        this.store = store;
    }

    @Transactional(rollbackFor = Exception.class)
    public void invalidate(Scope scope) {
        // 同一事务的多个库存行只刷新一次首页。提交前按固定顺序写任务，失败随业务一起回滚。
        Changes changes = TransactionSynchronizationManager.getSynchronizations().stream()
                .filter(Changes.class::isInstance).map(Changes.class::cast).findFirst().orElseGet(() -> {
                    Changes pending = new Changes();
                    TransactionSynchronizationManager.registerSynchronization(pending);
                    return pending;
                });
        changes.scopes.add(scope);
        changes.scopes.add(Scope.HOME);
    }

    private class Changes implements TransactionSynchronization {
        private final EnumSet<Scope> scopes = EnumSet.noneOf(Scope.class);
        private final List<Task> staged = new ArrayList<>();

        @Override
        public void beforeCommit(boolean readOnly) {
            if (readOnly) throw new IllegalStateException("只读事务不能写缓存失效任务");
            for (Scope scope : scopes) {
                Task task = new Task();
                task.setScope(scope);
                task.setGeneration(UUID.randomUUID().toString().replace("-", ""));
                if (tasks.stage(task) < 1) throw new IllegalStateException("写入缓存失效任务失败");
                staged.add(task);
            }
        }

        @Override
        public void afterCommit() {
            // 此时业务已提交。另起线程使用独立连接，避免沿用已提交事务或占用请求线程等 Redis。
            try {
                worker.execute(() -> staged.forEach(CacheInvalidationService.this::process));
            } catch (RuntimeException ex) {
                log.warn("缓存即时刷新未调度，等待持久化任务补偿", ex);
            }
        }
    }

    @Scheduled(fixedDelayString = "${warehouse.cache.retry-ms:2000}")
    public void retryDue() {
        try {
            tasks.due().forEach(this::process);
        } catch (RuntimeException ex) {
            log.error("扫描缓存失效任务失败，下次继续", ex);
        }
    }

    void process(Task task) {
        try {
            execute(task);
        } catch (RuntimeException ex) {
            log.error("缓存任务状态保存失败，保留待处理状态 scope={}", task.getScope(), ex);
        }
    }

    private void execute(Task task) {
        try {
            // 相同批次复用 SET NX 选出的版本。晚到的旧批次只会触碰旧命名空间。
            store.version(task.getScope(), task.getGeneration());
        } catch (RuntimeException ex) {
            int failures = task.getAttempts() + 1;
            int delay = failures >= MAX_FAILURES ? 0 : Math.min(300, 5 << (failures - 1));
            Throwable cause = ex;
            while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
            // 只存错误类别，不把 Redis 地址、凭证或命令参数写入任务表。
            String reason = cause.getClass().getSimpleName();
            if (cause.getMessage() != null && cause.getMessage().startsWith("OOM")) {
                reason = "Redis OOM: memory limit";
            } else if (cause instanceof java.net.ConnectException) {
                reason = "Redis connection refused";
            } else if (reason.contains("Timeout")) {
                reason = "Redis command or connection timeout";
            }
            if (tasks.fail(task, reason, delay) == 1 && delay == 0) {
                log.error("缓存补偿已达上限，需检查 Redis 并人工恢复 scope={} generation={} failures={}",
                        task.getScope(), task.getGeneration(), failures, ex);
            } else {
                log.warn("缓存失效失败 scope={} attempts={} delaySeconds={}", task.getScope(), failures, delay, ex);
            }
            return;
        }
        // 同一批次、同一重试次数只有一次回执能生效，0 行表示其他实例已处理或已产生新批次。
        tasks.complete(task);
    }

    @Override
    public void destroy() {
        worker.shutdownNow();
    }
}
