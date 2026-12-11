package com.ruoyi.common.core.domain.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 数据权限过滤条件（结构化）
 *
 * <p>用于替代原先由 {@code DataScopeAspect} 直接拼接的 SQL 片段（{@code ${params.dataScope}}）。
 * 切面只负责产出「条件类型 + 条件值」，SQL 语句本身由 Mapper XML 以静态标识符拼装，
 * 所有取值均通过 {@code #{}} 预编译绑定，从根本上杜绝 SQL 注入。</p>
 *
 * @author ruoyi
 */
@JsonIgnoreProperties({ "type", "deptId", "userId", "roleIds" })
public class DataScopeCondition implements Serializable
{
    private static final long serialVersionUID = 1L;

    /** 全部数据权限（不做任何过滤） */
    public static final String TYPE_ALL = "all";

    /** 自定义数据权限（按 sys_role_dept 关联的部门集合过滤） */
    public static final String TYPE_CUSTOM = "custom";

    /** 部门数据权限（仅本部门） */
    public static final String TYPE_DEPT = "dept";

    /** 部门及以下数据权限 */
    public static final String TYPE_DEPT_AND_CHILD = "deptAndChild";

    /** 仅本人数据权限 */
    public static final String TYPE_SELF = "self";

    /** 不匹配任何数据（兜底：角色未命中权限字符，或仅本人但查询未包含用户表） */
    public static final String TYPE_NONE = "none";

    /** 条件类型 */
    private String type;

    /** 部门ID（TYPE_DEPT / TYPE_DEPT_AND_CHILD 使用） */
    private Long deptId;

    /** 用户ID（TYPE_SELF 使用） */
    private Long userId;

    /** 角色ID集合（TYPE_CUSTOM 使用） */
    private List<Long> roleIds = new ArrayList<Long>();

    public DataScopeCondition()
    {
    }

    public DataScopeCondition(String type)
    {
        this.type = type;
    }

    /**
     * 构造指定类型的条件
     *
     * @param type 条件类型
     * @return 条件对象
     */
    public static DataScopeCondition of(String type)
    {
        return new DataScopeCondition(type);
    }

    /**
     * 全部数据权限
     */
    public static DataScopeCondition all()
    {
        return new DataScopeCondition(TYPE_ALL);
    }

    /**
     * 不匹配任何数据
     */
    public static DataScopeCondition none()
    {
        return new DataScopeCondition(TYPE_NONE);
    }

    /**
     * 本部门数据权限
     *
     * @param deptId 部门ID
     */
    public static DataScopeCondition dept(Long deptId)
    {
        DataScopeCondition condition = new DataScopeCondition(TYPE_DEPT);
        condition.setDeptId(deptId);
        return condition;
    }

    /**
     * 部门及以下数据权限
     *
     * @param deptId 部门ID
     */
    public static DataScopeCondition deptAndChild(Long deptId)
    {
        DataScopeCondition condition = new DataScopeCondition(TYPE_DEPT_AND_CHILD);
        condition.setDeptId(deptId);
        return condition;
    }

    /**
     * 仅本人数据权限
     *
     * @param userId 用户ID
     */
    public static DataScopeCondition self(Long userId)
    {
        DataScopeCondition condition = new DataScopeCondition(TYPE_SELF);
        condition.setUserId(userId);
        return condition;
    }

    /**
     * 自定义数据权限
     *
     * @param roleIds 角色ID集合
     */
    public static DataScopeCondition custom(List<Long> roleIds)
    {
        DataScopeCondition condition = new DataScopeCondition(TYPE_CUSTOM);
        condition.setRoleIds(roleIds);
        return condition;
    }

    public String getType()
    {
        return type;
    }

    public void setType(String type)
    {
        this.type = type;
    }

    public Long getDeptId()
    {
        return deptId;
    }

    public void setDeptId(Long deptId)
    {
        this.deptId = deptId;
    }

    public Long getUserId()
    {
        return userId;
    }

    public void setUserId(Long userId)
    {
        this.userId = userId;
    }

    public List<Long> getRoleIds()
    {
        return roleIds;
    }

    public void setRoleIds(List<Long> roleIds)
    {
        this.roleIds = roleIds == null ? new ArrayList<Long>() : new ArrayList<Long>(roleIds);
    }
}
