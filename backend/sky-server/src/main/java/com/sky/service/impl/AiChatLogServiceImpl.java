package com.sky.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.sky.entity.AiChatLog;
import com.sky.mapper.AiChatLogMapper;
import com.sky.service.AiChatLogService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AiChatLogServiceImpl implements AiChatLogService {

    @Autowired
    private AiChatLogMapper aiChatLogMapper;

    @Override
    @Async
    public void log(Long userId, String sessionId, String role, String content,
                    String toolName, String toolArgs, String toolResult, String model) {
        try {
            AiChatLog log = new AiChatLog();
            log.setUserId(userId);
            log.setSessionId(sessionId);
            log.setRole(role);
            log.setContent(content);
            log.setToolName(toolName);
            log.setToolArgs(toolArgs);
            log.setToolResult(toolResult);
            log.setModel(model);
            log.setCreateTime(LocalDateTime.now());
            aiChatLogMapper.insert(log);
        } catch (Exception e) {
            // 日志失败不阻断 AI 问答
        }
    }

    @Override
    public List<AiChatLog> listBySession(Long userId, String sessionId) {
        return aiChatLogMapper.selectList(//selectList查询多条数据，并且返回列表。属于mybatisplus
                new LambdaQueryWrapper<AiChatLog>()//MyBatis-Plus 的条件构造器，用来拼查询条件。
                        .eq(AiChatLog::getUserId, userId)
                        .eq(AiChatLog::getSessionId, sessionId)
                        .orderByAsc(AiChatLog::getId)//按 id 升序排序，就是按先后顺序。
        );
    }

    @Override
    public List<AiChatLog> listByUser(Long userId) {
        return aiChatLogMapper.selectList(
                new LambdaQueryWrapper<AiChatLog>()
                        .eq(AiChatLog::getUserId, userId)
                        .orderByDesc(AiChatLog::getId)//降序
                        .last("LIMIT 100")// MySQL 语法，只取最多 100 条数据 防止卡顿
        );
    }
}
