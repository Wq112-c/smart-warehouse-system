package com.sky.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.sky.cache.HomeStatisticsCache;
import com.sky.constant.StatusConstant;
import com.sky.dto.PurchaseDTO;
import com.sky.entity.Purchase;
import com.sky.exception.BaseException;
import com.sky.mapper.PurchaseDetailMapper;
import com.sky.mapper.PurchaseMapper;
import com.sky.service.purchaseService;
import com.sky.vo.PurchaseVO;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PurchaseServiceImpl implements purchaseService {
    @Autowired
    private HomeStatisticsCache homeStatisticsCache;
    @Autowired
    private PurchaseMapper purchaseMapper;
    @Autowired
    private PurchaseDetailMapper purchaseDetailMapper;

    @Override
    @Transactional(readOnly = true)
    public PurchaseVO getDetail(Long id) {
        StpUtil.checkPermission("purchase:query");
        checkId(id);
        Purchase purchase = requireVisible(id, StpUtil.getLoginIdAsLong(), StpUtil.hasRole("管理员"));
        PurchaseVO result = new PurchaseVO();
        BeanUtils.copyProperties(purchase, result);
        result.setPurchaseDetailList(purchaseDetailMapper.listByPurchaseId(id));
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitAudit(PurchaseDTO dto) {
        StpUtil.checkPermission("purchase:submitAudit");
        Long id = dto == null ? null : dto.getId();
        checkId(id);
        long userId = StpUtil.getLoginIdAsLong();
        boolean admin = StpUtil.hasRole("管理员");
        // 只允许重提已驳回的采购单，不覆盖金额、创建人或明细。
        if (purchaseMapper.resubmitRejected(id, userId, admin) != 1) {
            requireVisible(id, userId, admin);
            throw new BaseException("仅已驳回的采购单可以重新提交");
        }
        homeStatisticsCache.invalidate();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void audit(Long id, Integer auditStatus) {
        StpUtil.checkPermission("purchase:audit");
        checkId(id);
        if (!StatusConstant.PURCHASE_AUDIT_PASS.equals(auditStatus)
                && !StatusConstant.PURCHASE_AUDIT_REJECT.equals(auditStatus)) {
            throw new BaseException("审核结果只能为通过或驳回");
        }
        if (purchaseMapper.auditPending(id, auditStatus) != 1) {
            // 条件更新决定成败，失败后的查询仅用于区分错误。
            if (purchaseMapper.selectById(id) == null) {
                throw new BaseException("采购单不存在");
            }
            throw new BaseException("采购单已处理或不在待审核状态");
        }
        homeStatisticsCache.invalidate();
    }

    private Purchase requireVisible(Long id, long userId, boolean admin) {
        Purchase purchase = purchaseMapper.findVisible(id, userId, admin);
        if (purchase == null) {
            throw new BaseException("采购单不存在或无权访问");
        }
        return purchase;
    }

    private void checkId(Long id) {
        if (id == null || id <= 0) {
            throw new BaseException("采购单ID无效");
        }
    }
}
