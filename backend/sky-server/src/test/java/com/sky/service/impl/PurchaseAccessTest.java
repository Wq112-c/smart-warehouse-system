package com.sky.service.impl;

import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import com.sky.cache.HomeStatisticsCache;
import com.sky.dto.PurchaseDTO;
import com.sky.entity.Purchase;
import com.sky.exception.BaseException;
import com.sky.mapper.PurchaseDetailMapper;
import com.sky.mapper.PurchaseMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class PurchaseAccessTest {
    private final PurchaseMapper purchases = mock(PurchaseMapper.class);
    private final PurchaseDetailMapper details = mock(PurchaseDetailMapper.class);
    private final HomeStatisticsCache cache = mock(HomeStatisticsCache.class);
    private final PurchaseServiceImpl service = new PurchaseServiceImpl();
    private final StpLogic previous = StpUtil.getStpLogic();

    @BeforeEach
    void init() {
        ReflectionTestUtils.setField(service, "purchaseMapper", purchases);
        ReflectionTestUtils.setField(service, "purchaseDetailMapper", details);
        ReflectionTestUtils.setField(service, "homeStatisticsCache", cache);
        StpUtil.setStpLogic(new StpLogic("login") {
            @Override public Object getLoginId() { return 7L; }
            @Override public List<String> getRoleList(Object id) { return java.util.Collections.emptyList(); }
            @Override public List<String> getPermissionList(Object id) {
                return Arrays.asList("purchase:query", "purchase:submitAudit", "purchase:audit");
            }
        });
    }

    @AfterEach
    void restore() {
        StpUtil.setStpLogic(previous);
    }

    @Test
    void noVisibleHeaderNeverReadsDetailsOrCopiesNull() {
        assertThatThrownBy(() -> service.getDetail(9L))
                .isInstanceOf(BaseException.class).hasMessageContaining("不存在或无权");
        verifyNoInteractions(details, cache);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {-1, 0})
    void invalidIdFailsBeforeSql(Long id) {
        PurchaseDTO dto = new PurchaseDTO();
        dto.setId(id);
        assertThatThrownBy(() -> service.getDetail(id)).isInstanceOf(BaseException.class);
        assertThatThrownBy(() -> service.submitAudit(dto)).isInstanceOf(BaseException.class);
        assertThatThrownBy(() -> service.audit(id, 1)).isInstanceOf(BaseException.class);
        verifyNoInteractions(purchases, details, cache);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {-1, 0, 3, 99})
    void invalidDecisionIsNeverInterpretedAsRejection(Integer decision) {
        assertThatThrownBy(() -> service.audit(9L, decision))
                .isInstanceOf(BaseException.class).hasMessageContaining("审核结果");
        verifyNoInteractions(purchases, cache);
    }

    @Test
    void zeroUpdatedRowsCannotSucceedEvenWhenTheHeaderIsVisible() {
        PurchaseDTO dto = new PurchaseDTO();
        dto.setId(9L);
        Purchase visible = Purchase.builder().createUser(7L).id(9L).status(1).build();
        when(purchases.findVisible(9L, 7L, false)).thenReturn(visible);
        when(purchases.selectById(9L)).thenReturn(visible);
        when(purchases.resubmitRejected(9L, 7L, false)).thenReturn(0);
        when(purchases.auditPending(9L, 2)).thenReturn(0);
        assertThatThrownBy(() -> service.submitAudit(dto)).isInstanceOf(BaseException.class).hasMessageContaining("驳回");
        assertThatThrownBy(() -> service.audit(9L, 2)).isInstanceOf(BaseException.class).hasMessageContaining("待审核");
        verifyNoInteractions(cache);
    }
}
