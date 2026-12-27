package com.sky.ai.tool;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.entity.Material;
import com.sky.entity.Stock;
import com.sky.mapper.MaterialMapper;
import com.sky.mapper.StockMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class QueryStockWarningTool implements AiTool {

    @Autowired
    private StockMapper stockMapper;

    @Autowired
    private MaterialMapper materialMapper;

    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public String getName() {
        return "query_stock_warning";
    }

    @Override
    public String getDescription() {
        return "查询当前库存低于安全库存的物料预警列表";
    }

    @Override
    public Map<String, Object> getParametersSchema() {
        return new HashMap<>();
    }

    @Override
    public String permission() { return "stock:query"; }

    @Override
    public String execute(String argumentsJson, AiAccess access) {
        try {
            List<Stock> stockList = stockMapper.selectList(
                    new LambdaQueryWrapper<Stock>()
                            .apply("quantity < warn_num")
                            .last("LIMIT 20")
            );

            List<Map<String, Object>> result = new ArrayList<>();
            if (!stockList.isEmpty()) {
                List<Long> goodsIds = new ArrayList<>();
                for (Stock stock : stockList) {
                    goodsIds.add(stock.getGoodsId());
                }
                Map<Long, Material> materialMap = new HashMap<>();
                for (Material material : materialMapper.selectBatchIds(goodsIds)) {
                    materialMap.put(material.getId(), material);
                }

                for (Stock stock : stockList) {
                    Material material = materialMap.get(stock.getGoodsId());
                    Map<String, Object> item = new HashMap<>();
                    item.put("goodsId", stock.getGoodsId());
                    item.put("materialName", material == null ? "未知物料" : material.getMaterialName());
                    item.put("quantity", stock.getQuantity());
                    item.put("warnNum", stock.getWarnNum());
                    result.add(item);
                }
            }
            return objectMapper.writeValueAsString(result);
        } catch (Exception e) {
            return "{\"error\":\"查询库存预警失败\"}";
        }
    }
}
