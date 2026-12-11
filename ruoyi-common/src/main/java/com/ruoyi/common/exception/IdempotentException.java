package com.ruoyi.common.exception;

/**
 * 幂等冲突异常
 *
 * <p>同一幂等键重复提交时抛出，由 GlobalExceptionHandler 映射为 409。
 * 语义与「重复提交」区分：幂等返回首次处理结果或冲突，不作为系统异常处理。</p>
 *
 * @author ruoyi
 */
public class IdempotentException extends RuntimeException
{
    private static final long serialVersionUID = 1L;

    public IdempotentException(String message)
    {
        super(message);
    }
}
