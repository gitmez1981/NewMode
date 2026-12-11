package com.ruoyi.common.exception;

/**
 * 限流命中异常
 *
 * <p>由 GlobalExceptionHandler 统一映射为 HTTP 429，并写入 Retry-After 响应头。
 * 与业务异常分离，避免限流被兜底成 500 或「系统异常」。</p>
 *
 * @author ruoyi
 */
public class RateLimitExceedException extends RuntimeException
{
    private static final long serialVersionUID = 1L;

    /**
     * 建议重试等待秒数
     */
    private final int retryAfter;

    public RateLimitExceedException(String message, int retryAfter)
    {
        super(message);
        this.retryAfter = retryAfter;
    }

    public int getRetryAfter()
    {
        return retryAfter;
    }
}
