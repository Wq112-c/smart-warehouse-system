package com.sky.ai.tool;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.entity.Supplier;
import com.sky.mapper.SupplierMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class QuerySupplierTool implements AiTool {

    @Autowired
    private SupplierMapper supplierMapper;

    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public String getName() {
        return "query_supplier";
    }

    @Override
    public String getDescription() {
        return "根据供应商名称关键词查询供应商信息";
    }

    @Override
    public Map<String, Object> getParametersSchema() {
        Map<String, Object> properties = new HashMap<>();
        Map<String, Object> keyword = new HashMap<>();
        keyword.put("type", "string");
        keyword.put("description", "供应商名称关键词");
        properties.put("keyword", keyword);

        Map<String, Object> schema = new HashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        List<String> required = new ArrayList<>();
        required.add("keyword");
        schema.put("required", required);
        return schema;
    }

    @Override
    public String permission() { return "supplier:query"; }

    @Override
    public String execute(String argumentsJson, AiAccess access) {
        try {
            Map<String, Object> args = objectMapper.readValue(
                    argumentsJson,
                    new TypeReference<Map<String, Object>>() {
                    }
            );
            String keyword = args.get("keyword") == null ? "" : String.valueOf(args.get("keyword"));

            LambdaQueryWrapper<Supplier> wrapper = new LambdaQueryWrapper<>();
            if (!keyword.trim().isEmpty()) {
                wrapper.like(Supplier::getSupplierName, keyword.trim());
            }
            wrapper.last("LIMIT 20");

            List<Supplier> suppliers = supplierMapper.selectList(wrapper);
            List<Map<String, Object>> result = new ArrayList<>();
            for (Supplier supplier : suppliers) {
                Map<String, Object> item = new HashMap<>();
                item.put("id", supplier.getId());
                item.put("supplierName", supplier.getSupplierName());
                item.put("contactPerson", supplier.getContactPerson());
                item.put("phone", supplier.getPhone());
                item.put("address", supplier.getAddress());
                item.put("status", supplier.getStatus());
                result.add(item);
            }
            return objectMapper.writeValueAsString(result);
        } catch (Exception e) {
            return "{\"error\":\"查询供应商失败\"}";
        }
    }
}
