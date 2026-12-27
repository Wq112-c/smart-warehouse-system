package com.sky.ai.tool;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.entity.Material;
import com.sky.mapper.MaterialMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class QueryMaterialTool implements AiTool {

    @Autowired
    private MaterialMapper materialMapper;

    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public String getName() {
        return "query_material";
    }

    @Override
    public String getDescription() {
        return "根据物料名称关键词查询物料信息";
    }

    @Override
    public Map<String, Object> getParametersSchema() {
        Map<String, Object> properties = new HashMap<>();
        Map<String, Object> keyword = new HashMap<>();
        keyword.put("type", "string");
        keyword.put("description", "物料名称关键词");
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
    public String permission() { return "logistics:query"; }

    @Override
    public String execute(String argumentsJson, AiAccess access) {
        try {
            Map<String, Object> args = objectMapper.readValue(
                    argumentsJson,
                    new TypeReference<Map<String, Object>>() {
                    }
            );
            String keyword = args.get("keyword") == null ? "" : String.valueOf(args.get("keyword"));

            LambdaQueryWrapper<Material> wrapper = new LambdaQueryWrapper<>();
            if (!keyword.trim().isEmpty()) {
                wrapper.like(Material::getMaterialName, keyword.trim());
            }
            wrapper.last("LIMIT 20");

            List<Material> materials = materialMapper.selectList(wrapper);
            List<Map<String, Object>> result = new ArrayList<>();
            for (Material material : materials) {
                Map<String, Object> item = new HashMap<>();
                item.put("id", material.getId());
                item.put("materialName", material.getMaterialName());
                item.put("spec", material.getSpec());
                item.put("unit", material.getUnit());
                item.put("unitPrice", material.getUnitPrice());
                item.put("safeQty", material.getSafeQty());
                item.put("status", material.getStatus());
                result.add(item);
            }
            return objectMapper.writeValueAsString(result);
        } catch (Exception e) {
            return "{\"error\":\"查询物料失败\"}";
        }
    }
}
