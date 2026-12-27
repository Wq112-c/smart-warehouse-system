package com.sky.exception;

/**
 * AI 接口限流异常
 */
public class AiRateLimitException extends BaseException {

    public AiRateLimitException(String msg) {
        super(msg);
    }
}
