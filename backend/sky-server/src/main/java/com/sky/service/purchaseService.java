package com.sky.service;

import com.sky.dto.PurchaseDTO;
import com.sky.vo.PurchaseVO;

public interface purchaseService {
    void submitAudit(PurchaseDTO purchaseDTO);

    PurchaseVO getDetail(Long id);

    void audit(Long id, Integer auditStatus);
}
