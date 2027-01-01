package com.sky.service.impl;

import com.sky.cache.HomeStatisticsCache;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.sky.constant.StatusConstant;
import com.sky.entity.Material;
import com.sky.entity.Supplier;
import com.sky.entity.User;
import com.sky.entity.UserOrderDetail;
import com.sky.entity.UserOrderDetailItem;
import com.sky.exception.BaseException;
import com.sky.mapper.MaterialMapper;
import com.sky.mapper.OrderRequestMapper;
import com.sky.mapper.ShoppingCartMapper;
import com.sky.mapper.SupplierMapper;
import com.sky.mapper.UserMapper;
import com.sky.mapper.UserOrderDetailMapper;
import com.sky.mapper.UserOrdersMapper;
import com.sky.dto.UserOrdersDTO;
import com.sky.entity.UserOrders;
import com.sky.service.UserOrderDetailService;
import com.sky.service.UserOrdersService;
import com.sky.vo.OrderDetailVO;
import com.sky.vo.OrderSummaryVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

@Service
public class UserOrdersServiceImpl extends ServiceImpl<UserOrdersMapper, UserOrders>
        implements UserOrdersService {
    // 成交单价和小计为 DECIMAL(10,2)，主表总额为 DECIMAL(12,2)。
    private static final BigDecimal MAX_DETAIL_AMOUNT = new BigDecimal("99999999.99");
    private static final BigDecimal MAX_TOTAL_AMOUNT = new BigDecimal("9999999999.99");

    @Autowired
    private HomeStatisticsCache homeStatisticsCache;


    @Autowired
    private UserMapper userMapper;

    @Resource
    private UserOrderDetailService userorderDetailService;

    @Resource
    private UserOrderDetailMapper userOrderDetailMapper;

    @Resource
    private MaterialMapper materialMapper;

    @Resource
    private SupplierMapper supplierMapper;

    @Resource
    private OrderRequestMapper orderRequestMapper;

    @Resource
    private ShoppingCartMapper shoppingCartMapper;

    @Override
    public Page<OrderSummaryVO> listOrders(Long page, Long pageSize) {
        // MyBatis-Plus 的负数页大小会关闭分页，不能让客户端绕过限制。
        if (page == null || page < 1 || pageSize == null || pageSize < 1
                || pageSize > Integer.MAX_VALUE || page - 1 > Long.MAX_VALUE / pageSize) {
            throw new BaseException("分页参数无效");
        }
        long loginId = StpUtil.getLoginIdAsLong();
        Long ownerId = StpUtil.hasPermission("order:listAll") ? null : loginId;
        return baseMapper.selectSummaryPage(new Page<>(page, pageSize), ownerId);
    }

    @Override
    public OrderDetailVO getOrderDetail(Long id) {
        Long loginId = StpUtil.getLoginIdAsLong();
        OrderDetailVO order = baseMapper.selectDetailHeader(id);
        // 别人的订单与不存在的订单使用相同提示，授权通过后才查询明细。
        if (order == null || (!loginId.equals(order.getUserId())
                && !StpUtil.hasPermission("order:listAll"))) {
            throw new BaseException("订单不存在");
        }
        order.setItemList(userOrderDetailMapper.selectItemsByOrderId(id));
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createOrder(UserOrdersDTO dto) {
        if (dto == null || dto.getGoodsList() == null || dto.getGoodsList().isEmpty()) {
            throw new BaseException("订单至少需要一条物料明细");
        }
        Set<Long> ids = new TreeSet<>();
        Set<Long> cartIds = new TreeSet<>();
        for (UserOrderDetailItem item : dto.getGoodsList()) {
            if (item == null || item.getGoodsId() == null || item.getGoodsId() <= 0) {
                throw new BaseException("订单物料不能为空");
            }
            if (item.getNum() == null || item.getNum() <= 0) {
                throw new BaseException("订单数量必须为正整数");
            }
            if (item.getCartId() != null && (item.getCartId() <= 0 || !cartIds.add(item.getCartId()))) {
                throw new BaseException("购物车行无效或重复");
            }
            ids.add(item.getGoodsId());
        }
        if (dto.getSupplierId() == null || dto.getSupplierId() <= 0) {
            throw new BaseException("请选择有效的供应商");
        }

        boolean checkout = !cartIds.isEmpty();
        if (checkout && cartIds.size() != dto.getGoodsList().size()) {
            throw new BaseException("购物车结算必须提供每条物料的购物车行");
        }
        String requestId = dto.getRequestId();
        if (requestId == null || !requestId.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new BaseException("订单请求标识缺失或格式错误");
        }
        long loginId = StpUtil.getLoginIdAsLong();
        byte[] hash = requestHash(dto);
        // 同键事务在主键处排队。当前读取得首次提交的结果，回滚后则由本次请求建单。
        orderRequestMapper.claim(loginId, requestId, hash);
        OrderRequestMapper.StoredRequest saved = orderRequestMapper.lockResult(loginId, requestId);
        if (saved == null || !Arrays.equals(hash, saved.getRequestHash())) {
            throw new BaseException("该请求标识已用于其他订单内容，请使用新的请求标识");
        }
        if (saved.getOrderId() != null) {
            return saved.getOrderId();
        }
        if (checkout) {
            StpUtil.checkPermission("cart:manage");
        }

        UserOrders order = new UserOrders();
        order.setUserId(loginId);
        order.setSupplierId(dto.getSupplierId());

        User user = userMapper.selectById(loginId);
        String consignee = "";
        String phone = "";
        String address = "";
        if (user != null) {
            consignee = user.getConsignee() == null ? "" : user.getConsignee();
            phone = user.getPhone() == null ? "" : user.getPhone();
            address = user.getAddress() == null ? "" : user.getAddress();
        }
        order.setConsignee(consignee);
        order.setPhone(phone);
        order.setAddress(address);

        order.setRemark(dto.getRemark());
        order.setStatus(UserOrders.STATUS_PENDING);

        String orderNumber = System.currentTimeMillis() + String.format("%04d", Integer.valueOf((int)(Math.random() * 10000)));
        order.setOrderNumber(orderNumber);

        order.setCreateUser(loginId);
        order.setUpdateUser(loginId);
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());

        // 只对查询 ID 去重排序，保留每条原始明细的数量和顺序。
        Map<Long, Material> materials = lockOrderMaterials(dto.getSupplierId(), new ArrayList<>(ids));
        List<UserOrderDetail> detailList = new ArrayList<>(dto.getGoodsList().size());
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (UserOrderDetailItem item : dto.getGoodsList()) {
            Material material = materials.get(item.getGoodsId());
            if (material == null) {
                throw new BaseException("订单中有不存在的物料");
            }
            if (!StatusConstant.ENABLE.equals(material.getStatus())) {
                throw new BaseException("物料已停用或状态异常");
            }
            BigDecimal price = material.getUnitPrice();
            if (price == null || price.signum() < 0 || price.stripTrailingZeros().scale() > 2
                    || price.compareTo(MAX_DETAIL_AMOUNT) > 0) {
                throw new BaseException("物料单价无效");
            }
            BigDecimal subtotal = price.multiply(BigDecimal.valueOf(item.getNum()));
            if (subtotal.compareTo(MAX_DETAIL_AMOUNT) > 0) {
                throw new BaseException("物料小计超出金额范围");
            }
            totalAmount = totalAmount.add(subtotal);
            if (totalAmount.compareTo(MAX_TOTAL_AMOUNT) > 0) {
                throw new BaseException("订单总金额超出允许范围");
            }

            UserOrderDetail detail = new UserOrderDetail();
            detail.setMaterialId(material.getId());
            detail.setNum(item.getNum());
            detail.setPrice(price);
            detail.setSubtotal(subtotal);
            detailList.add(detail);
        }
        order.setTotalAmount(totalAmount);

        if (!this.save(order)) {
            throw new BaseException("保存订单失败");
        }
        Long orderId = order.getId();

        detailList.forEach(d -> {
            d.setOrderId(orderId);
            d.setCreateTime(LocalDateTime.now());
            d.setUpdateTime(LocalDateTime.now());
        });
        if (!userorderDetailService.saveBatch(detailList)) {
            throw new BaseException("保存订单明细失败");
        }
        if (checkout && shoppingCartMapper.deleteCheckedOut(loginId, dto.getGoodsList()) != dto.getGoodsList().size()) {
            throw new BaseException("购物车已变化，请刷新后重新选择");
        }
        if (orderRequestMapper.complete(loginId, requestId, orderId) != 1) {
            throw new BaseException("保存下单结果失败，请重试");
        }
        homeStatisticsCache.invalidate();
        return orderId;
    }

    // 仅用于识别同一个键下的内容冲突。排除客户端价格、总额、用户 ID 和明细顺序。
    private byte[] requestHash(UserOrdersDTO dto) {
        String lines = dto.getGoodsList().stream()
                .map(line -> line.getGoodsId() + ":" + line.getNum() + ":" + line.getCartId())
                .sorted().collect(Collectors.joining(","));
        String payload = dto.getSupplierId() + "|" + lines + "|" + (dto.getRemark() == null ? "" : dto.getRemark());
        try {
            return MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("无法生成订单请求摘要", ex);
        }
    }

    private Map<Long, Material> lockOrderMaterials(Long supplierId, List<Long> ids) {
        // 先供应商、后物料。两次当前读与主表、明细写入共用下单事务。
        try {
            Supplier supplier = supplierMapper.selectByIdForShare(supplierId);
            if (supplier == null) {
                throw new BaseException("供应商不存在");
            }
            if (!StatusConstant.ENABLE.equals(supplier.getStatus())) {
                throw new BaseException("供应商已停用或状态异常");
            }
            return materialMapper.selectByIdsForShare(ids).stream()
                    .collect(Collectors.toMap(Material::getId, material -> material));
        } catch (QueryTimeoutException ex) {
            throw new BaseException("物料或供应商信息正在更新，请稍后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void  payOrder (Long orderId, String operator) {
        // 1. 查询这个订单全部明细
        List<UserOrderDetail> detailList = userorderDetailService.lambdaQuery()
                .eq(UserOrderDetail::getOrderId, orderId)
                .list();//在 user_order_detail 表，查出 order_id 等于传入值的全部订单明细数据。

        if (detailList.isEmpty() || detailList.stream().anyMatch(d -> d.getNum() == null || d.getNum() <= 0)) {
            throw new BaseException("订单缺少有效物料明细");
        }
        boolean updated = lambdaUpdate()
                .eq(UserOrders::getId, orderId)
                .eq(UserOrders::getUserId, StpUtil.getLoginIdAsLong())
                .eq(UserOrders::getStatus, UserOrders.STATUS_PENDING)
                .set(UserOrders::getStatus, UserOrders.STATUS_PAID)
                .set(UserOrders::getUpdateTime, LocalDateTime.now())
                .update();
        if (!updated) {
            throw new BaseException("订单不存在或不在待付款状态");
        }
        homeStatisticsCache.invalidate();
    }
}