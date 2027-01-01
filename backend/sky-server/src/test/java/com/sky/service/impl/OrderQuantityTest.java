package com.sky.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.dto.CartAddDTO;
import com.sky.dto.CartUpdateNumDTO;
import com.sky.dto.UserOrdersDTO;
import com.sky.entity.UserOrderDetailItem;
import com.sky.exception.BaseException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderQuantityTest {
    private final UserOrdersServiceImpl orders = new UserOrdersServiceImpl();
    private final ShoppingCartServiceImpl cart = new ShoppingCartServiceImpl();

    @Test
    void rejectsMissingAndEmptyLinesBeforeSaving() {
        UserOrdersDTO dto = new UserOrdersDTO();
        assertThrows(BaseException.class, () -> orders.createOrder(dto));
        dto.setGoodsList(Collections.emptyList());
        assertThrows(BaseException.class, () -> orders.createOrder(dto));
        dto.setGoodsList(Collections.singletonList(null));
        assertThrows(BaseException.class, () -> orders.createOrder(dto));
    }

    @Test
    void rejectsInvalidSecondLineAndCartQuantities() {
        for (Integer num : Arrays.asList(null, 0, -1)) {
            UserOrdersDTO dto = new UserOrdersDTO();
            dto.setGoodsList(Arrays.asList(line(1), line(num)));
            assertThrows(BaseException.class, () -> orders.createOrder(dto));
            assertThrows(BaseException.class, () -> cart.addCart(1L, num, BigDecimal.ONE));
            assertThrows(BaseException.class, () -> cart.updateNum(1L, num, 0));
        }
    }

    @Test
    void doesNotTruncateFractionalOrOutOfRangeQuantities() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        for (Class<?> type : Arrays.asList(CartAddDTO.class, CartUpdateNumDTO.class, UserOrderDetailItem.class)) {
            for (String value : Arrays.asList("1.5", "2147483648")) {
                String json = "{\"num\":" + value + "}";
                assertThrows(JsonProcessingException.class, () -> mapper.readValue(json, type));
            }
        }
        CartAddDTO valid = mapper.readValue("{\"num\":2}", CartAddDTO.class);
        assertEquals(Integer.valueOf(2), valid.getNum());
    }

    private UserOrderDetailItem line(Integer num) {
        UserOrderDetailItem item = new UserOrderDetailItem();
        item.setGoodsId(1L);
        item.setPrice(BigDecimal.ONE);
        item.setNum(num);
        return item;
    }
}

