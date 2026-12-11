package com.ruoyi.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 自定义注解防止表单重复提交
 * 
 * @author ruoyi
 *
 */
@Inherited
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RepeatSubmit
{
    /**
     * 间隔时间(ms)，小于此时间视为重复提交。
     * 收紧到 2 秒，仅用于前端连点防护；业务幂等请使用 {@code @Idempotent} + 幂等键。
     */
    public int interval() default 2000;

    /**
     * 提示消息
     */
    public String message() default "不允许重复提交，请稍候再试";
}
