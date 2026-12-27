package com.sky.service;

import com.sky.dto.AiChatMessage;
import com.sky.dto.AiChatRequestDTO;
import com.sky.vo.AiChatResultVO;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public interface AiChatService {

    AiChatResultVO chat(AiChatRequestDTO request) throws Exception;

    void chatStream(AiChatRequestDTO request, SseEmitter emitter, Long userId, AtomicBoolean cancelled) throws Exception;

    List<AiChatMessage> getHistory(String sessionId);
}
