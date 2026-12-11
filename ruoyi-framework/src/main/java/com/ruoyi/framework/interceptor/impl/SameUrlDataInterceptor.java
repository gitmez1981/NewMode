package com.ruoyi.framework.interceptor.impl;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.common.annotation.RepeatSubmit;
import com.ruoyi.common.constant.CacheConstants;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.filter.RepeatedlyRequestWrapper;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.http.HttpHelper;
import com.ruoyi.common.utils.ip.IpUtils;
import com.ruoyi.framework.interceptor.RepeatSubmitInterceptor;

/**
 * 判断请求url和数据是否和上一次相同，
 * 如果和上次相同，则是重复提交表单。有效时间由 {@link RepeatSubmit#interval()} 指定。
 *
 * <p>改造要点：比对参数先剔除时间戳/nonce/traceId 等非业务字段并稳定排序，
 * 避免合法重试被误杀、带时间戳请求漏判；缓存与日志只保存参数摘要，不保存手机号、金额等原文；
 * 无 Token 的匿名接口（如登录）用 IP + User-Agent 摘要兜底，避免跨用户误判。</p>
 *
 * @author ruoyi
 */
@Component
public class SameUrlDataInterceptor extends RepeatSubmitInterceptor
{
    private static final Logger log = LoggerFactory.getLogger(SameUrlDataInterceptor.class);

    public final String REPEAT_PARAMS = "repeatParams";

    public final String REPEAT_TIME = "repeatTime";

    /** 比对参数时需要剔除的非业务字段 */
    private static final Set<String> IGNORED_PARAMS = new HashSet<String>(Arrays.asList(
            "timestamp", "timeStamp", "nonce", "traceId", "traceid", "requestId", "requestid", "_t"));

    // 令牌自定义标识
    @Value("${token.header}")
    private String header;

    @Autowired
    private RedisCache redisCache;

    @SuppressWarnings("unchecked")
    @Override
    public boolean isRepeatSubmit(HttpServletRequest request, RepeatSubmit annotation)
    {
        String nowParams = "";
        if (request instanceof RepeatedlyRequestWrapper)
        {
            RepeatedlyRequestWrapper repeatedlyRequest = (RepeatedlyRequestWrapper) request;
            nowParams = HttpHelper.getBodyString(repeatedlyRequest);
        }

        // body参数为空，获取Parameter的数据
        if (StringUtils.isEmpty(nowParams))
        {
            nowParams = JSON.toJSONString(request.getParameterMap());
        }

        // 规范化参数并取摘要：缓存与日志均不保存原文
        String paramDigest = digest(normalizeParams(nowParams));
        Map<String, Object> nowDataMap = new HashMap<String, Object>();
        nowDataMap.put(REPEAT_PARAMS, paramDigest);
        nowDataMap.put(REPEAT_TIME, System.currentTimeMillis());

        // 请求地址（作为存放cache的key值）
        String url = request.getRequestURI();

        // 唯一值：优先 Token；无 Token 的匿名接口用 IP + User-Agent 摘要兜底
        String submitKey = StringUtils.trimToEmpty(request.getHeader(header));
        if (StringUtils.isEmpty(submitKey))
        {
            String device = IpUtils.getIpAddr() + "-" + StringUtils.trimToEmpty(request.getHeader("User-Agent"));
            submitKey = "anon-" + digest(device);
        }

        // 唯一标识（指定key + url + 消息头）
        String cacheRepeatKey = CacheConstants.REPEAT_SUBMIT_KEY + url + submitKey;

        Object sessionObj = redisCache.getCacheObject(cacheRepeatKey);
        if (sessionObj != null)
        {
            Map<String, Object> sessionMap = (Map<String, Object>) sessionObj;
            if (sessionMap.containsKey(url))
            {
                Map<String, Object> preDataMap = (Map<String, Object>) sessionMap.get(url);
                if (compareParams(nowDataMap, preDataMap) && compareTime(nowDataMap, preDataMap, annotation.interval()))
                {
                    log.debug("检测到重复提交,地址'{}',参数摘要'{}'", url, paramDigest);
                    return true;
                }
            }
        }
        Map<String, Object> cacheMap = new HashMap<String, Object>();
        cacheMap.put(url, nowDataMap);
        redisCache.setCacheObject(cacheRepeatKey, cacheMap, annotation.interval(), TimeUnit.MILLISECONDS);
        return false;
    }

    /**
     * 参数规范化：JSON 对象剔除时间戳/nonce/traceId 等非业务字段后按键稳定排序；
     * 非 JSON（如 form 表单）保持原文，避免改变既有语义。
     */
    private String normalizeParams(String raw)
    {
        if (StringUtils.isEmpty(raw))
        {
            return raw;
        }
        try
        {
            JSONObject json = JSON.parseObject(raw);
            if (json == null)
            {
                return raw;
            }
            for (String field : IGNORED_PARAMS)
            {
                json.remove(field);
            }
            return JSON.toJSONString(new TreeMap<String, Object>(json));
        }
        catch (Exception e)
        {
            // 非 JSON 内容（form-urlencoded 等）按原文处理，保持兼容
            return raw;
        }
    }

    /**
     * 生成摘要（MD5，仅用于比对与日志定位，不做安全用途）
     */
    private String digest(String value)
    {
        return DigestUtils.md5DigestAsHex(value.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 判断参数是否相同（比较规范化后的摘要）
     */
    private boolean compareParams(Map<String, Object> nowMap, Map<String, Object> preMap)
    {
        String nowParams = (String) nowMap.get(REPEAT_PARAMS);
        String preParams = (String) preMap.get(REPEAT_PARAMS);
        return nowParams.equals(preParams);
    }

    /**
     * 判断两次间隔时间
     */
    private boolean compareTime(Map<String, Object> nowMap, Map<String, Object> preMap, int interval)
    {
        long time1 = (Long) nowMap.get(REPEAT_TIME);
        long time2 = (Long) preMap.get(REPEAT_TIME);
        if ((time1 - time2) < interval)
        {
            return true;
        }
        return false;
    }
}
