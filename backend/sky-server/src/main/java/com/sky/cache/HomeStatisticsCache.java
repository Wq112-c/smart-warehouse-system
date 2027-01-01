package com.sky.cache;

import com.fasterxml.jackson.core.type.TypeReference;
import com.sky.mapper.CacheInvalidationMapper.Scope;
import com.sky.vo.HomeStatisticsVO;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.function.Supplier;

@Component
public class HomeStatisticsCache {
    private final CatalogCache cache;

    public HomeStatisticsCache(CatalogCache cache) {
        this.cache = cache;
    }

    public HomeStatisticsVO getOrLoad(Supplier<HomeStatisticsVO> loader) {
        // 日期参与缓存键，跨天重新计算今日订单数。
        return cache.getOrLoad(Scope.HOME, "statistics:" + LocalDate.now(), 300,
                new TypeReference<HomeStatisticsVO>() {}, loader);
    }

    public void invalidate() {
        cache.invalidate(Scope.HOME);
    }
}
