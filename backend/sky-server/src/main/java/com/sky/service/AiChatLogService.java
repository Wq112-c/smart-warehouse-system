package com.sky.service;

import com.sky.entity.AiChatLog;

import java.util.List;

public interface AiChatLogService {

    void log(Long userId, String sessionId, String role, String content,
             String toolName, String toolArgs, String toolResult, String model);

    List<AiChatLog> listBySession(Long userId, String sessionId);

    List<AiChatLog> listByUser(Long userId);
}
