package com.sky.ai.tool;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.entity.Purchase;
import com.sky.mapper.PurchaseMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class QueryPurchaseStatisticsTool implements AiTool {

    @Autowired
    private PurchaseMapper purchaseMapper;

    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public String getName() {
        return "query_purchase_statistics";
    }

    @Override
    public String getDescription() {
        return "查询采购单数量和采购金额统计信息";
    }

    @Override
    public Map<String, Object> getParametersSchema() {
        return new HashMap<>();
    }

    @Override
    public String permission() { return "purchase:stat"; }

    @Override
    public String execute(String argumentsJson, AiAccess access) {
        try {
            long pendingCount = purchaseMapper.selectCount(
                    new LambdaQueryWrapper<Purchase>().eq(Purchase::getStatus, 0)
            );
            long passedCount = purchaseMapper.selectCount(
                    new LambdaQueryWrapper<Purchase>().eq(Purchase::getStatus, 1)
            );
            long rejectedCount = purchaseMapper.selectCount(
                    new LambdaQueryWrapper<Purchase>().eq(Purchase::getStatus, 2)
            );

            BigDecimal totalAmount = BigDecimal.ZERO;
            List<Purchase> purchases = purchaseMapper.selectList(null);
            for (Purchase purchase : purchases) {
                if (purchase.getTotalAmount() != null) {
                    totalAmount = totalAmount.add(purchase.getTotalAmount());
                }
            }

            Map<String, Object> result = new HashMap<>();
            result.put("totalCount", purchases.size());
            result.put("pendingCount", pendingCount);
            result.put("passedCount", passedCount);
            result.put("rejectedCount", rejectedCount);
            result.put("totalAmount", totalAmount);
            return objectMapper.writeValueAsString(result);
        } catch (Exception e) {
            return "{\"error\":\"查询采购统计失败\"}";
        }
    }
}
