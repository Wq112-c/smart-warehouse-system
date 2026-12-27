package com.sky.service.impl;

import com.sky.cache.HomeStatisticsCache;
import com.sky.mapper.PurchaseDetailMapper;
import com.sky.entity.PurchaseDetail;
import com.sky.mapper.PurchaseMapper;
import com.sky.constant.StatusConstant;
import com.sky.dto.PurchaseDTO;
import com.sky.entity.Purchase;
import com.sky.service.purchaseService;
import com.sky.vo.PurchaseVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
public class PurchaseServiceImpl implements purchaseService {
    @Autowired
    private HomeStatisticsCache homeStatisticsCache;

     @Autowired
     private PurchaseMapper purchaseMapper;
     @Autowired
     private PurchaseDetailMapper purchaseDetailMapper;


    @Override
    public void submitAudit(PurchaseDTO purchaseDTO) {
        // DTO转实体
        Purchase purchase = new Purchase();
        BeanUtils.copyProperties(purchaseDTO, purchase);

        // ✅核心：提交审核，状态设置为【待审核】
        purchase.setStatus(StatusConstant.ORDER_PENDING_AUDIT);

        // 插入数据库
        purchaseMapper.update(purchase);
        homeStatisticsCache.invalidate();
    }

    @Override
    public PurchaseVO getDetail(Long id) {
        //查询采购主表
        Purchase purchase = purchaseMapper.getById(id);
        //查询采购明细
        List<PurchaseDetail> detailList = purchaseDetailMapper.listByPurchaseId(id);

        //组装VO
        PurchaseVO purchaseVO = new PurchaseVO();
        BeanUtils.copyProperties(purchase, purchaseVO);
        purchaseVO.setPurchaseDetailList(detailList);
        return purchaseVO;
    }
}
