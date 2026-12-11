package com.ruoyi.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 业务幂等注解
 *
 * <p>用于收款、合同变更、审批通过、仓库收发、预算扣减等关键写接口。
 * 请求需携带 {@code X-Idempotency-Key} 请求头，服务端用 Redis SETNX 占位，
 * 数据库唯一索引兜底；业务失败时释放占位以允许合法重试。</p>
 *
 * @author ruoyi
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Idempotent
{
    /**
     * 幂等键有效期（秒），需覆盖最长重试窗口与异步回执时间
     */
    public int expire() default 300;

    /**
     * 缺少幂等键或重复提交时的提示消息
     */
    public String message() default "重复请求，请勿重复提交";

    /**
     * 请求头名称
     */
    public String header() default "X-Idempotency-Key";
}
