package com.sky.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "sky.ai")
public class AiProperties {
    private String baseUrl;   // 接 base-url
    private String apiKey;    // 接 api-key
    private String model;     // 接 model
}