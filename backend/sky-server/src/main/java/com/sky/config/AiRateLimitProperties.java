package com.sky.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * AI 接口每用户限流配置
 */
@Data
@Component
@ConfigurationProperties(prefix = "sky.ai.rate-limit")
public class AiRateLimitProperties {

    /** 是否开启限流 */
    private boolean enabled = true;

    /** 每个时间窗口内每个用户允许的 AI 请求次数 */
    private int maxRequests = 10;

    /** 统计窗口秒数 */
    private int windowSeconds = 60;
}
