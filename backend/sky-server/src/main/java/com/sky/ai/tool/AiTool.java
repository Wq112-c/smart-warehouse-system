package com.sky.ai.tool;

import java.util.Map;

public interface AiTool {

    String getName();

    String getDescription();

    Map<String, Object> getParametersSchema();

    String permission();

    String execute(String argumentsJson, AiAccess access);
}
