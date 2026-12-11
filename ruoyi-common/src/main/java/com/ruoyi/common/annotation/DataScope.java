package com.ruoyi.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 数据权限过滤注解
 *
 * <p><b>契约说明（P1-5 参数化改造后）</b>：切面不再拼接任何 SQL 字符串，只产出结构化的
 * 数据权限条件（条件类型 + 条件值），SQL 语句由对应 Mapper XML 中的静态标识符拼装，
 * 取值一律通过 {@code #{}} 预编译绑定。因此：</p>
 * <ul>
 *   <li>{@link #userAlias()}：标识「查询是否包含用户表」。为空时「仅本人」数据权限降级为不匹配任何数据。</li>
 *   <li>{@link #deptAlias()}、{@link #userField()}、{@link #deptField()}：仅做标识符合法性校验（白名单），
 *       实际使用的表别名与字段名由 Mapper XML 固定，需与本注解保持一致。</li>
 * </ul>
 *
 * @author ruoyi
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface DataScope
{
    /**
     * 用户表的别名
     */
    public String userAlias() default "";

    /**
     * 部门表的别名
     */
    public String deptAlias() default "";

    /**
     * 用户字段名
     */
    public String userField() default "user_id";

    /**
     * 部门字段名
     */
    public String deptField() default "dept_id";

    /**
     * 权限字符（用于多个角色匹配符合要求的权限）默认根据权限注解@ss获取，多个权限用逗号分隔开来
     */
    public String permission() default "";
}
