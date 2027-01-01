package com.sky.service.impl;

import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.cache.HomeStatisticsCache;
import com.sky.config.JacksonConfig;
import com.sky.dto.CartAddDTO;
import com.sky.dto.UserOrdersDTO;
import com.sky.entity.Material;
import com.sky.entity.Supplier;
import com.sky.entity.UserOrderDetailItem;
import com.sky.entity.UserOrders;
import com.sky.exception.BaseException;
import com.sky.mapper.MaterialMapper;
import com.sky.mapper.OrderRequestMapper;
import com.sky.mapper.SupplierMapper;
import com.sky.mapper.UserMapper;
import com.sky.mapper.UserOrdersMapper;
import com.sky.service.UserOrderDetailService;
import com.sky.vo.CartVO;
import com.sky.vo.UserOrderDetailVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class OrderPricingTest {
    private final UserOrdersServiceImpl service = new UserOrdersServiceImpl();
    private final SupplierMapper suppliers = mock(SupplierMapper.class);
    private final MaterialMapper materials = mock(MaterialMapper.class);
    private final UserOrdersMapper orders = mock(UserOrdersMapper.class);
    private final OrderRequestMapper requests = mock(OrderRequestMapper.class);
    private final UserOrderDetailService details = mock(UserOrderDetailService.class);
    private final Supplier supplier = Supplier.builder().id(5L).status(1).build();
    private final Material material = material(1L, "8.00");
    private final UserOrdersDTO request = new UserOrdersDTO();
    private final StpLogic previous = StpUtil.getStpLogic();

    @BeforeEach
    void arrange() {
        StpUtil.setStpLogic(new StpLogic("login") {
            @Override public long getLoginIdAsLong() { return 7L; }
        });
        ReflectionTestUtils.setField(service, "supplierMapper", suppliers);
        ReflectionTestUtils.setField(service, "materialMapper", materials);
        ReflectionTestUtils.setField(service, "userMapper", mock(UserMapper.class));
        ReflectionTestUtils.setField(service, "baseMapper", orders);
        ReflectionTestUtils.setField(service, "userorderDetailService", details);
        ReflectionTestUtils.setField(service, "homeStatisticsCache", mock(HomeStatisticsCache.class));
        when(suppliers.selectByIdForShare(5L)).thenReturn(supplier);
        when(materials.selectByIdsForShare(Collections.singletonList(1L)))
                .thenReturn(Collections.singletonList(material));
        ReflectionTestUtils.setField(service, "orderRequestMapper", requests);
        OrderRequestMapper.StoredRequest claimed = new OrderRequestMapper.StoredRequest();
        doAnswer(call -> {
            claimed.setRequestHash(call.getArgument(2));
            return null;
        }).when(requests).claim(eq(7L), anyString(), any(byte[].class));
        when(requests.lockResult(eq(7L), anyString())).thenReturn(claimed);
        when(requests.complete(eq(7L), anyString(), eq(42L))).thenReturn(1);
        when(orders.insert(any(UserOrders.class))).thenAnswer(call -> {
            ((UserOrders) call.getArgument(0)).setId(42L);
            return 1;
        });
        when(details.saveBatch(anyCollection())).thenReturn(true);
        request.setRequestId("pricing");
        request.setSupplierId(5L);
        request.setGoodsList(Collections.singletonList(line(1, 10)));
    }

    @AfterEach
    void restoreLogin() {
        StpUtil.setStpLogic(previous);
    }

    private static Material material(long id, String price) {
        Material m = new Material();
        m.setId(id);
        m.setStatus(1);
        m.setUnitPrice(new BigDecimal(price));
        return m;
    }

    private static UserOrderDetailItem line(long id, int quantity) {
        UserOrderDetailItem item = new UserOrderDetailItem();
        item.setGoodsId(id);
        item.setNum(quantity);
        item.setPrice(new BigDecimal("0.01")); // 绕过 JSON 直接传 Java 对象，服务层也必须忽略。
        return item;
    }

    private static ObjectMapper jsonMapper() {
        Jackson2ObjectMapperBuilder builder = Jackson2ObjectMapperBuilder.json();
        new JacksonConfig().jacksonCustomizer().customize(builder);
        return builder.build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.01", "0", "-5", "null", "\"6.50\"", "\"bad\"", "{}"})
    void ignoresJsonPricesButKeepsIdsAndQuantity(String price) throws Exception {
        ObjectMapper json = jsonMapper();
        String body = "{\"num\":10,\"price\":" + price;
        CartAddDTO cart = json.readValue(body + ",\"materialId\":1}", CartAddDTO.class);
        UserOrdersDTO order = json.readValue("{\"requestId\":\"pricing\",\"supplierId\":5,\"totalAmount\":0.01,\"goodsList\":["
                + body + ",\"goodsId\":1}]}", UserOrdersDTO.class);
        assertThat(cart.getPrice()).isNull();
        assertThat(cart.getNum()).isEqualTo(10);
        assertThat(cart.getMaterialId()).isEqualTo(1L);
        assertThat(order.getGoodsList().get(0).getPrice()).isNull();
        submitAndAssertTotal(order, "80.00");
    }

    @Test
    void priceIsStillVisibleInResponses() throws Exception {
        CartVO cart = new CartVO();
        cart.setPrice(material.getUnitPrice());
        UserOrderDetailVO detail = new UserOrderDetailVO();
        detail.setPrice(material.getUnitPrice());
        ObjectMapper json = jsonMapper();
        for (Object response : Arrays.asList(cart, detail)) {
            assertThat(json.readTree(json.writeValueAsString(response)).get("price").decimalValue())
                    .isEqualByComparingTo("8.00");
        }
    }

    @Test
    void locksSupplierThenDistinctSortedIdsAndPricesEveryLine() {
        request.setGoodsList(Arrays.asList(line(2, 1), line(1, 2), line(2, 2)));
        when(materials.selectByIdsForShare(Arrays.asList(1L, 2L)))
                .thenReturn(Arrays.asList(material, material(2, "1.25")));
        submitAndAssertTotal(request, "19.75");
        InOrder calls = inOrder(suppliers, materials);
        calls.verify(suppliers).selectByIdForShare(5L);
        calls.verify(materials).selectByIdsForShare(Arrays.asList(1L, 2L));
        verifyNoMoreInteractions(materials, suppliers);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {0, 2, -1})
    void invalidSupplierStatusStopsBeforeLockingMaterials(Integer status) {
        supplier.setStatus(status);
        rejectBeforeWrite("供应商已停用");
        verifyNoInteractions(materials);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {0, 2, -1})
    void invalidMaterialStatusIsRejected(Integer status) {
        material.setStatus(status);
        rejectBeforeWrite("物料已停用");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-0.01", "0.001", "100000000.00"})
    void invalidDatabasePriceHasNoClientFallback(String price) {
        material.setUnitPrice(price == null ? null : new BigDecimal(price));
        rejectBeforeWrite("物料单价无效");
    }

    @Test
    void zeroIsAValidDatabasePrice() {
        material.setUnitPrice(BigDecimal.ZERO);
        submitAndAssertTotal(request, "0");
    }

    @Test
    void validIntQuantityCanOverflowSubtotal() {
        request.setGoodsList(Collections.singletonList(line(1, 12500000)));
        rejectBeforeWrite("物料小计超出");
    }

    @Test
    void acceptsExactDecimalLimitsThenRejectsOneCentMore() {
        material.setUnitPrice(new BigDecimal("99999999.99"));
        when(materials.selectByIdsForShare(Arrays.asList(1L, 2L)))
                .thenReturn(Arrays.asList(material, material(2, "0.01")));
        UserOrderDetailItem last = line(2, 100);
        request.setGoodsList(new ArrayList<>(Collections.nCopies(100, line(1, 1))));
        request.getGoodsList().add(last);
        rejectBeforeWrite("订单总金额超出");
        last.setNum(99);
        submitAndAssertTotal(request, "9999999999.99");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "bad key", "01234567890123456789012345678901234567890123456789012345678901234"})
    void invalidRequestIdCannotBypassDeduplication(String id) {
        request.setRequestId(id);
        rejectBeforeWrite("订单请求标识");
        verifyNoInteractions(requests, suppliers, materials);
    }

    @Test
    void missingCompletionMustFailTheTransaction() {
        when(requests.complete(7L, "pricing", 42L)).thenReturn(0);
        assertThatThrownBy(() -> service.createOrder(request)).isInstanceOf(BaseException.class)
                .hasMessageContaining("保存下单结果失败");
    }

    private void submitAndAssertTotal(UserOrdersDTO dto, String total) {
        service.createOrder(dto);
        ArgumentCaptor<UserOrders> saved = ArgumentCaptor.forClass(UserOrders.class);
        verify(orders).insert(saved.capture());
        assertThat(saved.getValue().getTotalAmount()).isEqualByComparingTo(total);
    }

    private void rejectBeforeWrite(String message) {
        assertThatThrownBy(() -> service.createOrder(request))
                .isInstanceOf(BaseException.class).hasMessageContaining(message);
        verifyNoInteractions(orders, details);
    }
}
