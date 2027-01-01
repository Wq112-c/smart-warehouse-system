package com.sky.service.impl;

import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.cache.HomeStatisticsCache;
import com.sky.dto.StockInDTO;
import com.sky.entity.Material;
import com.sky.entity.Stock;
import com.sky.entity.StockRecord;
import com.sky.exception.BaseException;
import com.sky.mapper.StockMapper;
import com.sky.mapper.StockRecordMapper;
import com.sky.service.MaterialService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ManualStockTest {
    private final StockServiceImpl service = new StockServiceImpl();
    private final StockMapper stock = mock(StockMapper.class);
    private final StockRecordMapper records = mock(StockRecordMapper.class);
    private final MaterialService materials = mock(MaterialService.class);
    private final HomeStatisticsCache cache = mock(HomeStatisticsCache.class);
    private final StpLogic previous = StpUtil.getStpLogic();
    private final StockInDTO dto = new StockInDTO();

    @BeforeEach
    void init() {
        StpUtil.setStpLogic(new StpLogic("login") {
            @Override public long getLoginIdAsLong() { return 7L; }
            @Override public void checkPermission(String key) { assertThat(key).isEqualTo("stock:out"); }
        });
        ReflectionTestUtils.setField(service, "stockMapper", stock);
        ReflectionTestUtils.setField(service, "stockRecordMapper", records);
        ReflectionTestUtils.setField(service, "materialService", materials);
        ReflectionTestUtils.setField(service, "homeStatisticsCache", cache);
        dto.setGoodsId(9L);
        dto.setQuantity(3);
        dto.setRequestId("ABC123");
    }

    @AfterEach
    void restore() {
        StpUtil.setStpLogic(previous);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "not a key", "01234567890123456789012345678901234567890123456789012345678901234"})
    void rejectsInvalidKeyBeforeAnyWrite(String key) {
        dto.setRequestId(key);
        assertThatThrownBy(() -> service.manualOut(dto)).isInstanceOf(BaseException.class).hasMessageContaining("标识");
        verifyNoInteractions(stock, records, cache);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {0, -3})
    void rejectsInvalidQuantity(Integer num) {
        dto.setQuantity(num);
        assertThatThrownBy(() -> service.manualOut(dto)).isInstanceOf(BaseException.class).hasMessageContaining("正整数");
        verifyNoInteractions(stock, records, cache);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.5", "2147483648"})
    void jsonMustNotTruncateQuantity(String num) {
        assertThatThrownBy(() -> new ObjectMapper().readValue("{\"quantity\":" + num + "}", StockInDTO.class))
                .isInstanceOf(JsonProcessingException.class);
    }

    @Test
    void goodsIdMustNotBeRoundedOrTruncated() throws Exception {
        ObjectMapper json = new ObjectMapper();
        assertThatThrownBy(() -> json.readValue("{\"goodsId\":1.5}", StockInDTO.class))
                .isInstanceOf(JsonProcessingException.class);
        assertThat(json.readValue("{\"goodsId\":1}", StockInDTO.class).getGoodsId()).isEqualTo(1L);
        assertThat(json.readValue("{\"goodsId\":\"9007199254740993\"}", StockInDTO.class).getGoodsId())
                .isEqualTo(9007199254740993L);
    }

    @Test
    void missingLedgerUpdateFailsAndDoesNotRefreshCache() {
        StockRecord pending = StockRecord.builder().id(1L).type(2).operator("7").goodsId(9L).num(3)
                .stockBefore(0).stockAfter(0).build();
        when(records.lockManual("ABC123")).thenReturn(pending);
        when(materials.getById(9L)).thenReturn(new Material());
        Stock row = new Stock();
        row.setQuantity(20);
        when(stock.selectOne(any())).thenReturn(row);
        when(stock.updateStockWithVersion(row)).thenReturn(1);
        when(records.finishManual(pending)).thenReturn(0);
        assertThatThrownBy(() -> service.manualOut(dto)).isInstanceOf(BaseException.class).hasMessageContaining("流水");
        verify(stock).updateStockWithVersion(row);
        verifyNoInteractions(cache);
    }
}
