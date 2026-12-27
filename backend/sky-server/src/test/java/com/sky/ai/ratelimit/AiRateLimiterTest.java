package com.sky.ai.ratelimit;

import com.sky.config.AiRateLimitProperties;
import com.sky.exception.AiRateLimitException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiRateLimiterTest {

    private StringRedisTemplate stringRedisTemplate;
    private AiRateLimitProperties properties;
    private AiRateLimiter aiRateLimiter;

    @BeforeEach
    void setUp() {
        stringRedisTemplate = mock(StringRedisTemplate.class);
        properties = new AiRateLimitProperties();
        aiRateLimiter = new AiRateLimiter(stringRedisTemplate, properties);
    }

    @Test
    void allowsRequestWhenCountIsWithinLimit() {
        when(stringRedisTemplate.execute(any(RedisScript.class), anyList(), any()))
                .thenReturn(5L);

        assertDoesNotThrow(() -> aiRateLimiter.checkLimit(1L, "chat"));
    }

    @Test
    void rejectsRequestWhenCountExceedsLimit() {
        properties.setMaxRequests(10);
        when(stringRedisTemplate.execute(any(RedisScript.class), anyList(), any()))
                .thenReturn(11L);

        assertThrows(AiRateLimitException.class, () -> aiRateLimiter.checkLimit(1L, "chat"));
    }

    @Test
    void usesPerUserKey() {
        when(stringRedisTemplate.execute(any(RedisScript.class), anyList(), any()))
                .thenReturn(1L);

        aiRateLimiter.checkLimit(42L, "chat_stream");

        ArgumentCaptor<List<String>> keyCaptor = ArgumentCaptor.forClass(List.class);
        verify(stringRedisTemplate).execute(any(RedisScript.class), keyCaptor.capture(), any());
        assertEquals(List.of("ai:rate:limit:user:42"), keyCaptor.getValue());
    }

    @Test
    void disabledRateLimitAllowsAnyRequest() {
        properties.setEnabled(false);

        assertDoesNotThrow(() -> aiRateLimiter.checkLimit(1L, "chat"));
        verify(stringRedisTemplate, never()).execute(any(RedisScript.class), anyList(), any());
    }

    @Test
    void redisFailureDoesNotBlockRequest() {
        when(stringRedisTemplate.execute(any(RedisScript.class), anyList(), any()))
                .thenThrow(new RuntimeException("redis down"));

        assertDoesNotThrow(() -> aiRateLimiter.checkLimit(1L, "chat"));
    }
}
