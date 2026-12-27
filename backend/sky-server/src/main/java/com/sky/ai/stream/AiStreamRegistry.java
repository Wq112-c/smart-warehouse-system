package com.sky.ai.stream;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 记录每个用户正在进行的流式 AI 生成，供“停止生成”时主动结束 SSE。
 */
@Component
public class AiStreamRegistry {

    private final Map<String, SseEmitter> emitters = new ConcurrentHashMap<>();

    public void register(Long userId, String sessionId, SseEmitter emitter) {
        emitters.put(key(userId, sessionId), emitter);
    }

    public void unregister(Long userId, String sessionId, SseEmitter emitter) {
        emitters.remove(key(userId, sessionId), emitter);
    }

    public boolean stop(Long userId, String sessionId) {//管理所有正在流式输出的 AI 聊天长连接，支持主动停止生成。
        SseEmitter emitter = emitters.remove(key(userId, sessionId));//SseEmitter（sse） 长连接  emitters.remove从emitters里删掉这条记录
        if (emitter == null) {
            return false;//表示停止失败
        }
        emitter.complete();//关闭sse推送 ai停止生成文字
        return true;//表示停止成功
    }

    private String key(Long userId, String sessionId) {
        return userId + ":" + sessionId;
    }
}
