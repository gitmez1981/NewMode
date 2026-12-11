package com.ruoyi.common.enums;

/**
 * 限流类型
 *
 * @author ruoyi
 */

public enum LimitType
{
    /**
     * 默认策略全局限流
     */
    DEFAULT,

    /**
     * 根据请求者IP进行限流（登录、验证码等匿名接口）
     */
    IP,

    /**
     * 根据登录用户 + 门店（部门）进行限流（资金、库存类接口，避免 NAT 误伤）
     */
    USER,

    /**
     * 根据门店（部门）维度进行限流
     */
    STORE
}
