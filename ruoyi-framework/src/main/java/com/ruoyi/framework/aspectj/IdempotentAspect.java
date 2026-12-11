package com.ruoyi.framework.aspectj;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;
import com.ruoyi.common.annotation.Idempotent;
import com.ruoyi.common.constant.CacheConstants;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.IdempotentException;
import com.ruoyi.common.utils.ServletUtils;
import com.ruoyi.common.utils.StringUtils;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 业务幂等处理
 *
 * <p>同一幂等键在有效期内只允许占位一次：占位成功才执行业务，业务返回失败或抛异常时
 * 释放占位以允许合法重试。Redis 记录只保存占位值，不保存请求参数，避免敏感字段入缓存。</p>
 *
 * @author ruoyi
 */
@Aspect
@Component
public class IdempotentAspect
{
    private static final Logger log = LoggerFactory.getLogger(IdempotentAspect.class);

    /** 占位值：处理中 */
    private static final String PROCESSING = "PROCESSING";

    @Autowired
    private RedisCache redisCache;

    @Around("@annotation(idempotent)")
    public Object around(ProceedingJoinPoint point, Idempotent idempotent) throws Throwable
    {
        HttpServletRequest request = ServletUtils.getRequest();
        if (request == null)
        {
            // 非 Web 上下文（定时任务、消息队列）不使用幂等占位
            return point.proceed();
        }

        String idempotencyKey = StringUtils.trimToEmpty(request.getHeader(idempotent.header()));
        if (StringUtils.isEmpty(idempotencyKey))
        {
            throw new IdempotentException("缺少幂等键请求头 " + idempotent.header());
        }

        String key = buildKey(point, idempotencyKey);
        boolean acquired = false;
        try
        {
            acquired = redisCache.setCacheObjectIfAbsent(key, PROCESSING, idempotent.expire(), java.util.concurrent.TimeUnit.SECONDS);
            if (!acquired)
            {
                throw new IdempotentException(idempotent.message());
            }
            Object result = point.proceed();
            // AjaxResult 失败时释放占位，允许合法重试
            if (result instanceof AjaxResult && !((AjaxResult) result).isSuccess())
            {
                redisCache.deleteObject(key);
            }
            return result;
        }
        catch (IdempotentException e)
        {
            throw e;
        }
        catch (Throwable e)
        {
            // 业务异常同样释放占位
            if (acquired)
            {
                redisCache.deleteObject(key);
            }
            throw e;
        }
    }

    /**
     * 幂等 key = 前缀 + 类方法名 + 幂等键摘要，避免把原始键值写进 Redis 与日志
     */
    private String buildKey(ProceedingJoinPoint point, String idempotencyKey)
    {
        MethodSignature signature = (MethodSignature) point.getSignature();
        Method method = signature.getMethod();
        String methodKey = method.getDeclaringClass().getName() + "-" + method.getName();
        String digest = DigestUtils.md5DigestAsHex(idempotencyKey.getBytes(StandardCharsets.UTF_8));
        return CacheConstants.IDEMPOTENT_KEY + methodKey + "-" + digest;
    }
}
