package com.ruoyi.framework.aspectj;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;
import com.ruoyi.common.annotation.RateLimiter;
import com.ruoyi.common.enums.LimitType;
import com.ruoyi.common.exception.RateLimitExceedException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.ip.IpUtils;

/**
 * 限流处理
 *
 * <p>限流命中抛出 {@link RateLimitExceedException}，由全局异常处理器映射为 429
 * 并携带 Retry-After；Redis 故障时按注解 {@code failClosed} 选择失败关闭或失败开放。
 * 日志只记录缓存 key 的摘要，不记录 IP、账号等原文。</p>
 *
 * @author ruoyi
 */
@Aspect
@Component
public class RateLimiterAspect
{
    private static final Logger log = LoggerFactory.getLogger(RateLimiterAspect.class);

    private RedisTemplate<Object, Object> redisTemplate;

    private RedisScript<Long> limitScript;

    @Autowired
    public void setRedisTemplate1(RedisTemplate<Object, Object> redisTemplate)
    {
        this.redisTemplate = redisTemplate;
    }

    @Autowired
    public void setLimitScript(RedisScript<Long> limitScript)
    {
        this.limitScript = limitScript;
    }

    @Before("@annotation(rateLimiter)")
    public void doBefore(JoinPoint point, RateLimiter rateLimiter) throws Throwable
    {
        int time = rateLimiter.time();
        int count = rateLimiter.count();

        String combineKey = getCombineKey(rateLimiter, point);
        List<Object> keys = Collections.singletonList(combineKey);
        try
        {
            Long number = redisTemplate.execute(limitScript, keys, count, time);
            if (StringUtils.isNull(number) || number.intValue() > count)
            {
                throw new RateLimitExceedException(rateLimiter.message(), time);
            }
            log.debug("限流校验通过,上限'{}',当前'{}',key摘要'{}'", count, number.intValue(), mask(combineKey));
        }
        catch (RateLimitExceedException e)
        {
            // 真正限流命中，按 429 返回，保留 Retry-After
            throw e;
        }
        catch (Exception e)
        {
            // Redis 不可用时的降级策略：由注解声明，不写死在切面里
            if (rateLimiter.failClosed())
            {
                log.error("限流服务不可用（失败关闭）,key摘要'{}'", mask(combineKey), e);
                throw new RateLimitExceedException("系统繁忙，请稍后再试", time);
            }
            log.warn("限流服务不可用（失败开放）,key摘要'{}'", mask(combineKey), e);
        }
    }

    /**
     * 构造限流缓存 key：前缀 + 维度值 + 类方法名 + 附加片段。
     */
    public String getCombineKey(RateLimiter rateLimiter, JoinPoint point)
    {
        StringBuffer stringBuffer = new StringBuffer(rateLimiter.key());
        // 维度前缀，避免不同维度、不同账号落到同一个桶
        stringBuffer.append(rateLimiter.limitType().name()).append("-");
        if (rateLimiter.limitType() == LimitType.IP)
        {
            stringBuffer.append(IpUtils.getIpAddr()).append("-");
        }
        else if (rateLimiter.limitType() == LimitType.USER)
        {
            // 用户 + 门店（部门）维度：既区分账号，又避免 NAT 误伤
            stringBuffer.append(resolveUserId()).append("-").append(resolveDeptId()).append("-");
        }
        else if (rateLimiter.limitType() == LimitType.STORE)
        {
            stringBuffer.append(resolveDeptId()).append("-");
        }
        // 类 + 方法，保证同一接口同一桶
        MethodSignature signature = (MethodSignature) point.getSignature();
        Method method = signature.getMethod();
        Class<?> targetClass = method.getDeclaringClass();
        stringBuffer.append(targetClass.getName()).append("-").append(method.getName());
        // 附加静态片段
        for (String part : rateLimiter.keyParts())
        {
            if (StringUtils.isNotEmpty(part))
            {
                stringBuffer.append("-").append(part);
            }
        }
        return stringBuffer.toString();
    }

    private String resolveUserId()
    {
        try
        {
            return String.valueOf(SecurityUtils.getUserId());
        }
        catch (Exception e)
        {
            return "anonymous";
        }
    }

    private String resolveDeptId()
    {
        try
        {
            return String.valueOf(SecurityUtils.getDeptId());
        }
        catch (Exception e)
        {
            return "none";
        }
    }

    /**
     * key 摘要，避免把 IP、账号等原文写进日志
     */
    private String mask(String key)
    {
        return DigestUtils.md5DigestAsHex(key.getBytes(StandardCharsets.UTF_8)).substring(0, 12);
    }
}
