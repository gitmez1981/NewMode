package com.ruoyi.framework.aspectj;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.stereotype.Component;
import com.ruoyi.common.annotation.DataScope;
import com.ruoyi.common.constant.Constants;
import com.ruoyi.common.constant.UserConstants;
import com.ruoyi.common.core.domain.BaseEntity;
import com.ruoyi.common.core.domain.entity.SysRole;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.core.domain.model.DataScopeCondition;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.core.text.Convert;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.framework.security.context.PermissionContextHolder;

/**
 * 数据过滤处理
 *
 * <p>本切面只负责产出「结构化的数据权限条件」（条件类型 + 条件值），不再拼接任何 SQL 字符串。
 * SQL 语句由 Mapper XML 以静态标识符拼装，取值统一走 {@code #{}} 预编译绑定，
 * 因此数据权限过滤不存在 SQL 注入面。</p>
 *
 * @author ruoyi
 */
@Aspect
@Component
public class DataScopeAspect
{
    /**
     * 数据权限过滤关键字
     */
    public static final String DATA_SCOPE = "dataScope";

    /**
     * 拼接进 SQL 的表名/字段名白名单：仅允许字母、数字、下划线，且不以数字开头。
     * 别名与字段名最终由 Mapper XML 中的静态标识符决定，切面侧仅做配置合法性校验，
     * 一旦被篡改立即失败，杜绝标识符注入。
     */
    private static final Pattern SQL_IDENTIFIER_PATTERN = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]{0,31}$");

    @Before("@annotation(controllerDataScope)")
    public void doBefore(JoinPoint point, DataScope controllerDataScope) throws Throwable
    {
        clearDataScope(point);
        handleDataScope(point, controllerDataScope);
    }

    protected void handleDataScope(final JoinPoint joinPoint, DataScope controllerDataScope)
    {
        // 获取当前的用户
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (StringUtils.isNotNull(loginUser))
        {
            SysUser currentUser = loginUser.getUser();
            // 如果是超级管理员，则不过滤数据
            if (StringUtils.isNotNull(currentUser) && !currentUser.isAdmin())
            {
                String permission = StringUtils.defaultIfEmpty(controllerDataScope.permission(), PermissionContextHolder.getContext());
                dataScopeFilter(joinPoint, currentUser, controllerDataScope.userAlias(), controllerDataScope.deptAlias(), controllerDataScope.userField(), controllerDataScope.deptField(), permission);
            }
        }
    }

    /**
     * 数据范围过滤
     *
     * <p>产出结构化条件列表，交由 Mapper XML 渲染为带预编译参数的 SQL。</p>
     *
     * @param joinPoint 切点
     * @param user 用户
     * @param deptAlias 部门别名
     * @param userAlias 用户别名
     * @param permission 权限字符
     */
    public static void dataScopeFilter(JoinPoint joinPoint, SysUser user, String userAlias, String deptAlias, String userField, String deptField, String permission)
    {
        // 别名/字段名仅用于配置校验，SQL 片段不再由本方法拼装
        validateSqlIdentifier(userAlias, "userAlias");
        validateSqlIdentifier(deptAlias, "deptAlias");
        validateSqlIdentifier(userField, "userField");
        validateSqlIdentifier(deptField, "deptField");

        List<DataScopeCondition> conditions = new ArrayList<DataScopeCondition>();
        // 已处理过的数据权限类型（同一类型只处理一次，与原实现语义保持一致）
        List<String> handledScopes = new ArrayList<String>();
        List<Long> scopeCustomIds = new ArrayList<Long>();
        user.getRoles().forEach(role -> {
            if (Constants.Dept.DATA_SCOPE_CUSTOM.equals(role.getDataScope()) && StringUtils.equals(role.getStatus(), UserConstants.ROLE_NORMAL) && (StringUtils.isEmpty(permission) || StringUtils.containsAny(role.getPermissions(), Convert.toStrArray(permission))))
            {
                scopeCustomIds.add(role.getRoleId());
            }
        });

        for (SysRole role : user.getRoles())
        {
            String dataScope = role.getDataScope();
            if (handledScopes.contains(dataScope) || StringUtils.equals(role.getStatus(), UserConstants.ROLE_DISABLE))
            {
                continue;
            }
            if (StringUtils.isNotEmpty(permission) && !StringUtils.containsAny(role.getPermissions(), Convert.toStrArray(permission)))
            {
                continue;
            }
            DataScopeCondition condition;
            if (Constants.Dept.DATA_SCOPE_ALL.equals(dataScope))
            {
                // 全部数据权限：丢弃其余条件，不做任何过滤
                conditions.clear();
                conditions.add(DataScopeCondition.all());
                handledScopes.add(dataScope);
                break;
            }
            else if (Constants.Dept.DATA_SCOPE_CUSTOM.equals(dataScope))
            {
                // 自定义数据权限：多个角色合并为一次 IN 查询（剔除空值，避免绑定 null）
                List<Long> roleIds = scopeCustomIds.size() > 1 ? scopeCustomIds : Collections.singletonList(role.getRoleId());
                List<Long> validRoleIds = new ArrayList<Long>();
                for (Long roleId : roleIds)
                {
                    if (roleId != null)
                    {
                        validRoleIds.add(roleId);
                    }
                }
                condition = validRoleIds.isEmpty() ? DataScopeCondition.none() : DataScopeCondition.custom(validRoleIds);
                conditions.add(condition);
            }
            else if (Constants.Dept.DATA_SCOPE_DEPT.equals(dataScope))
            {
                // 部门ID为空时按不匹配任何数据处理，避免绑定 null 值
                condition = user.getDeptId() == null ? DataScopeCondition.none() : DataScopeCondition.dept(user.getDeptId());
                conditions.add(condition);
            }
            else if (Constants.Dept.DATA_SCOPE_DEPT_AND_CHILD.equals(dataScope))
            {
                condition = user.getDeptId() == null ? DataScopeCondition.none() : DataScopeCondition.deptAndChild(user.getDeptId());
                conditions.add(condition);
            }
            else if (Constants.Dept.DATA_SCOPE_SELF.equals(dataScope))
            {
                if (StringUtils.isNotBlank(userAlias) && user.getUserId() != null)
                {
                    conditions.add(DataScopeCondition.self(user.getUserId()));
                }
                else
                {
                    // 数据权限为仅本人且查询未包含用户表，不查询任何数据
                    conditions.add(DataScopeCondition.none());
                }
            }
            else
            {
                // 未知的数据权限类型：按不匹配任何数据处理（失败即关闭，避免越权）
                conditions.add(DataScopeCondition.none());
            }
            handledScopes.add(dataScope);
        }

        // 角色都不包含传递过来的权限字符，这个时候条件列表也会为空，所以要限制一下,不查询任何数据
        if (conditions.isEmpty())
        {
            conditions.add(DataScopeCondition.none());
        }

        Object params = joinPoint.getArgs()[0];
        if (StringUtils.isNotNull(params) && params instanceof BaseEntity)
        {
            BaseEntity baseEntity = (BaseEntity) params;
            baseEntity.getParams().put(DATA_SCOPE, conditions);
        }
    }

    /**
     * 拼接权限sql前先清空params.dataScope参数防止注入
     */
    private void clearDataScope(final JoinPoint joinPoint)
    {
        Object params = joinPoint.getArgs()[0];
        if (StringUtils.isNotNull(params) && params instanceof BaseEntity)
        {
            BaseEntity baseEntity = (BaseEntity) params;
            baseEntity.getParams().put(DATA_SCOPE, new ArrayList<DataScopeCondition>());
        }
    }

    /**
     * 校验将被拼接进 SQL 的表别名 / 字段名
     *
     * @param value 标识符
     * @param name  标识符名称（用于报错定位）
     */
    private static void validateSqlIdentifier(String value, String name)
    {
        if (StringUtils.isNotEmpty(value) && !SQL_IDENTIFIER_PATTERN.matcher(value).matches())
        {
            throw new IllegalArgumentException("数据权限参数[" + name + "]不合法：" + value);
        }
    }
}
