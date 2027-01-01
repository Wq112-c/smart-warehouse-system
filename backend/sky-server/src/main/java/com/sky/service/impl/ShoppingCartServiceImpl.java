package com.sky.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sky.constant.StatusConstant;
import com.sky.entity.Material;
import com.sky.entity.ShoppingCart;
import com.sky.exception.BaseException;
import com.sky.mapper.MaterialMapper;
import com.sky.mapper.ShoppingCartMapper;
import com.sky.service.ShoppingCartService;
import com.sky.vo.CartVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.SQLException;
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
    public void addCart(Long materialId, Integer num, BigDecimal ignoredPrice) {
        checkQuantity(num);
        long userId = StpUtil.getLoginIdAsLong();
        if (materialId == null || materialId <= 0) {
            throw new BaseException("购物车物料不存在");
        }
        try {
            if (baseMapper.increment(userId, materialId, num, StatusConstant.ENABLE) == 0) {
                // 只在未写入时查询具体原因，绝不使用这次查询的结果重试写入。
                Material material = materialMapper.selectById(materialId);
                if (material == null) {
                    throw new BaseException("购物车物料不存在");
                }
                if (!StatusConstant.ENABLE.equals(material.getStatus())) {
                    throw new BaseException("物料已停用或状态异常");
                }
                if (material.getUnitPrice() == null || material.getUnitPrice().signum() < 0) {
                    throw new BaseException("物料单价无效");
                }
                throw new BaseException("物料信息已变化，请刷新后重试");
            }
        } catch (DataAccessException ex) {
            Throwable cause = ex.getMostSpecificCause();
            if (cause instanceof SQLException && ((SQLException) cause).getErrorCode() == 3819
                    && cause.getMessage().contains("chk_cart_num_positive")) {
                throw new BaseException("购物车数量超出上限（2147483647）");
            }
            throw ex;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updateNum(Long cartId, Integer num, Integer version) {
        checkQuantity(num);
        if (cartId == null || cartId <= 0 || version == null || version < 0 || version == Integer.MAX_VALUE) {
            throw new BaseException("购物车标识或版本无效，请刷新购物车");
        }
        long userId = StpUtil.getLoginIdAsLong();
        if (baseMapper.updateNumIfCurrent(cartId, userId, num, version, StatusConstant.ENABLE) != 1) {
            // 不暴露其他用户的购物车是否存在，也不自动重试旧的绝对数量。
            throw new BaseException("购物车已变化或物料不可用，请刷新购物车后重试");
        }
        return version + 1;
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
            vo.setVersion(cart.getVersion());
            Material mat = matMap.get(cart.getMaterialId());
            if (mat != null) {
                vo.setPrice(mat.getUnitPrice());
                vo.setMaterialName(mat.getMaterialName());
                vo.setSpec(mat.getSpec());
                vo.setUnit(mat.getUnit());
            }
            return vo;
        }).collect(Collectors.toList());
    }
}