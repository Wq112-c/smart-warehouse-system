package com.sky.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sky.entity.Material;
import com.sky.entity.ShoppingCart;
import com.sky.exception.BaseException;
import com.sky.mapper.MaterialMapper;
import com.sky.mapper.ShoppingCartMapper;
import com.sky.service.ShoppingCartService;
import com.sky.vo.CartVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ShoppingCartServiceImpl extends ServiceImpl<ShoppingCartMapper, ShoppingCart>
        implements ShoppingCartService {

    @Autowired
    private MaterialMapper materialMapper;

    private void checkQuantity(Integer num) {
        if (num == null || num <= 0) {
            throw new BaseException("购物车数量必须为正整数");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addCart(Long materialId, Integer num, BigDecimal price) {
        checkQuantity(num);
        if (materialId == null || materialMapper.selectById(materialId) == null) {
            throw new BaseException("购物车物料不存在");
        }
        Long userId = Long.valueOf(StpUtil.getLoginIdAsLong());
        LambdaQueryWrapper<ShoppingCart> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(ShoppingCart::getUserId, userId)
                .eq(ShoppingCart::getMaterialId, materialId);
        ShoppingCart cart = this.getOne(wrapper);
        if (cart != null) {
            checkQuantity(cart.getNum());
            if (num > Integer.MAX_VALUE - cart.getNum()) {
                throw new BaseException("购物车数量超出范围");
            }
            cart.setNum(cart.getNum() + num);
            cart.setUpdateTime(LocalDateTime.now());
            this.updateById(cart);
        } else {
            ShoppingCart newCart = new ShoppingCart();
            newCart.setUserId(userId);
            newCart.setMaterialId(materialId);
            newCart.setNum(num);
            newCart.setPrice(price);
            newCart.setCreateTime(LocalDateTime.now());
            newCart.setUpdateTime(LocalDateTime.now());
            this.save(newCart);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateNum(Long cartId, Integer num) {
        checkQuantity(num);
        Long userId = Long.valueOf(StpUtil.getLoginIdAsLong());
        ShoppingCart cart = this.getById(cartId);
        if (cart == null || !cart.getUserId().equals(userId)) {
            throw new RuntimeException("无权限");
        }
        cart.setNum(num);
        cart.setUpdateTime(LocalDateTime.now());
        this.updateById(cart);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeOne(Long cartId) {
        Long userId = Long.valueOf(StpUtil.getLoginIdAsLong());
        LambdaQueryWrapper<ShoppingCart> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(ShoppingCart::getId, cartId)
                .eq(ShoppingCart::getUserId, userId);
        this.remove(wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeBatch(List<Long> cartIdList) {
        Long userId = Long.valueOf(StpUtil.getLoginIdAsLong());
        LambdaQueryWrapper<ShoppingCart> wrapper = Wrappers.lambdaQuery();
        wrapper.in(ShoppingCart::getId, cartIdList)
                .eq(ShoppingCart::getUserId, userId);
        this.remove(wrapper);
    }

    @Override
    public List<CartVO> listCart() {
        Long userId = Long.valueOf(StpUtil.getLoginIdAsLong());
        List<ShoppingCart> cartList = this.list(Wrappers.lambdaQuery(ShoppingCart.class)
                .eq(ShoppingCart::getUserId, userId));
        if (CollectionUtils.isEmpty(cartList)) {
            return Collections.emptyList();
        }
        List<Long> midList = cartList.stream().map(ShoppingCart::getMaterialId).collect(Collectors.toList());
        List<Material> materialList = materialMapper.selectBatchIds(midList);
        Map<Long, Material> matMap = materialList.stream()
                .collect(Collectors.toMap(Material::getId, m -> m));

        return cartList.stream().map(cart -> {
            CartVO vo = new CartVO();
            vo.setId(cart.getId());
            vo.setMaterialId(cart.getMaterialId());
            vo.setNum(cart.getNum());
            vo.setPrice(cart.getPrice());
            Material mat = matMap.get(cart.getMaterialId());
            if (mat != null) {
                vo.setMaterialName(mat.getMaterialName());
                vo.setSpec(mat.getSpec());
                vo.setUnit(mat.getUnit());
            }
            return vo;
        }).collect(Collectors.toList());
    }
}