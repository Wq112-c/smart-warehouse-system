package com.sky.ai.ratelimit;

import com.sky.config.AiRateLimitProperties;
import com.sky.constant.MessageConstant;
import com.sky.exception.AiRateLimitException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.util.Collections;

/**
 * 基于 Redis 固定窗口的每用户 AI 接口限流器。
 * chat、chat/stream、evaluate 共用同一用户配额。
 */
@Service
public class AiRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(AiRateLimiter.class);
    private static final String KEY_PREFIX = "ai:rate:limit:user:";
    private static final String INCREMENT_SCRIPT =
            "local current = redis.call('INCR', KEYS[1])\n" +
            "if current == 1 then\n" +
            "  redis.call('EXPIRE', KEYS[1], ARGV[1])\n" +
            "end\n" +
            "return current;";
    private static final RedisScript<Long> INCREMENT_SCRIPT_HANDLE =
            new DefaultRedisScript<>(INCREMENT_SCRIPT, Long.class);

    private final StringRedisTemplate stringRedisTemplate;
    private final AiRateLimitProperties rateLimitProperties;

    public AiRateLimiter(StringRedisTemplate stringRedisTemplate,
                         AiRateLimitProperties rateLimitProperties) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.rateLimitProperties = rateLimitProperties;
    }

    /**
     * 检查并记录一次 AI 请求，超过配额时抛出限流异常。
     *
     * @param userId 当前登录用户 id
     * @param action 触发请求的接口，如 chat、chat_stream、evaluate
     */
    public void checkLimit(Long userId, String action) {
        if (!rateLimitProperties.isEnabled() || userId == null) {
            return;
        }

        String key = KEY_PREFIX + userId;
        try {
            Long count = stringRedisTemplate.execute(
                    INCREMENT_SCRIPT_HANDLE,
                    Collections.singletonList(key),
                    String.valueOf(rateLimitProperties.getWindowSeconds())
            );
            if (count != null && count > rateLimitProperties.getMaxRequests()) {
                log.warn("AI rate limit exceeded, userId={}, action={}, count={}, max={}",
                        userId, action, count, rateLimitProperties.getMaxRequests());
                throw new AiRateLimitException(MessageConstant.AI_RATE_LIMIT_EXCEEDED);
            }
        } catch (AiRateLimitException e) {
            throw e;
        } catch (Exception e) {
            // Redis 不可用时放行，避免限流组件影响 AI 主流程
            log.warn("AI rate limiter unavailable, allowing request, userId={}, action={}",
                    userId, action, e);
        }
    }
}
