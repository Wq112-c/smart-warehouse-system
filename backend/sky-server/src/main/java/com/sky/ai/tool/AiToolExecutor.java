package com.sky.ai.tool;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component//SpringBoot 会自动收集所有带 @Component、实现 AiTool 的工具，注入到列表里
public class AiToolExecutor {

    private final Map<String, AiTool> tools = new HashMap<>();

    public AiToolExecutor(List<AiTool> toolList) {
        for (AiTool tool : toolList) {
            tools.put(tool.getName(), tool);
        }
    }

    public List<Map<String, Object>> getToolSchemas(AiAccess access) {
        List<Map<String, Object>> schemas = new ArrayList<>();
        for (AiTool tool : tools.values()) {
            if (!access.allows(tool.permission())) continue;
            Map<String, Object> function = new HashMap<>();
            function.put("name", tool.getName());
            function.put("description", tool.getDescription());
            function.put("parameters", tool.getParametersSchema());

            Map<String, Object> schema = new HashMap<>();
            schema.put("type", "function");
            schema.put("function", function);
            schemas.add(schema);
        }
        return schemas;
    }
                   //执行
    public String execute(String name, String argumentsJson, AiAccess access) {//argumentsJson一串json文本
        AiTool tool = tools.get(name);
        if (tool == null) {
            return "{\"error\":\"未知工具\"}";
        }
        if (!access.allows(tool.permission())) {
            return "{\"error\":\"无查询权限\"}";
        }
        return tool.execute(argumentsJson, access);
    }

    public String getToolDescription(String name) {//获取工具说明，找不到就返回工具名兜底。
        AiTool tool = tools.get(name);
        return tool == null ? name : tool.getDescription();
    }
}
