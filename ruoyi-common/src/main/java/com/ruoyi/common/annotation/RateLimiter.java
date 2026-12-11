package com.ruoyi.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import com.ruoyi.common.constant.CacheConstants;
import com.ruoyi.common.enums.LimitType;

/**
 * 限流注解
 * 
 * @author ruoyi
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimiter
{
    /**
     * 限流key
     */
    public String key() default CacheConstants.RATE_LIMIT_KEY;

    /**
     * 限流时间,单位秒
     */
    public int time() default 60;

    /**
     * 限流次数
     */
    public int count() default 100;

    /**
     * 限流类型
     */
    public LimitType limitType() default LimitType.DEFAULT;

    /**
     * 附加的限流维度片段。
     *
     * <p>用于在方法维度之外进一步区分桶，例如登录接口传入验证码 uuid 的常量标识，
     * 或同一接口按业务子类型分流。实际值来自请求参数名时请谨慎，避免把手机号、
     * 金额等敏感原文写入 Redis key；仅支持静态片段，日志只记录 key 哈希。</p>
     */
    public String[] keyParts() default {};

    /**
     * Redis 异常时的降级策略：true=失败关闭（拒绝访问并告警，认证/资金类接口使用），
     * false=失败开放（放行并记录告警，查询类接口使用）。
     */
    public boolean failClosed() default false;

    /**
     * 命中限流时的提示消息
     */
    public String message() default "访问过于频繁，请稍候再试";
}
