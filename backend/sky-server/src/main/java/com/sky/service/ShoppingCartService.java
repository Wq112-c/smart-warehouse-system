package com.sky.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.sky.entity.ShoppingCart;
import com.sky.vo.CartVO;

import java.math.BigDecimal;
import java.util.List;

public interface ShoppingCartService extends IService<ShoppingCart> {
    // 添加购物车（存在就累加数量）
    void addCart(Long materialId, Integer num, BigDecimal price);
    // 按原版本修改数量，返回新版本
    int updateNum(Long cartId, Integer num, Integer version);
    // 删除单条
    void removeOne(Long cartId);
    // 批量删除
    void removeBatch(List<Long> cartIdList);
    // 查询当前用户购物车（带出物料名）
    List<CartVO> listCart();
}