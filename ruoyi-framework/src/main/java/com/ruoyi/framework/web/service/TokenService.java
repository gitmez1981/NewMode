package com.ruoyi.framework.web.service;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import javax.crypto.SecretKey;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.ruoyi.common.constant.CacheConstants;
import com.ruoyi.common.constant.Constants;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.utils.ServletUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.http.UserAgentUtils;
import com.ruoyi.common.utils.ip.AddressUtils;
import com.ruoyi.common.utils.ip.IpUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * token验证处理
 *
 * @author ruoyi
 */
@Component
public class TokenService
{
    private static final Logger log = LoggerFactory.getLogger(TokenService.class);

    /**
     * HMAC-SHA 签名算法要求的最小密钥长度（字节），即 256 位。
     * 依据 RFC 7518 第 3.2 节：HMAC-SHA 算法所使用的密钥长度不得小于其哈希输出长度。
     */
    public static final int MIN_SECRET_BYTES = 32;

    // 令牌自定义标识
    @Value("${token.header}")
    private String header;

    // 令牌秘钥（Base64 编码，解码后不得少于 32 字节）
    @Value("${token.secret}")
    private String secret;

    // 令牌有效期（默认30分钟）
    @Value("${token.expireTime}")
    private int expireTime;

    protected static final long MILLIS_SECOND = 1000;

    protected static final long MILLIS_MINUTE = 60 * MILLIS_SECOND;

    private static final Long MILLIS_MINUTE_TWENTY = 20 * 60 * 1000L;

    @Autowired
    private RedisCache redisCache;

    /**
     * 签名密钥。启动时构建并校验强度，不满足要求直接终止应用启动。
     */
    private SecretKey secretKey;

    /**
     * 初始化签名密钥。
     * 密钥为空 / 非法 Base64 / 强度不足时直接抛出异常终止启动，避免带着弱密钥上线。
     */
    @PostConstruct
    public void init()
    {
        this.secretKey = buildSecretKey(secret);
        log.info("令牌签名密钥校验通过，解码后长度 {} 字节，签名算法 {}", secretKey.getEncoded().length,
                secretKey.getAlgorithm());
    }

    /**
     * 构建并校验签名密钥
     *
     * @param secret Base64 编码的密钥
     * @return 签名密钥
     */
    private SecretKey buildSecretKey(String secret)
    {
        if (StringUtils.isEmpty(secret))
        {
            throw new IllegalStateException("令牌密钥未配置（token.secret），请通过环境变量 TOKEN_SECRET 注入");
        }
        byte[] keyBytes;
        try
        {
            keyBytes = Base64.getDecoder().decode(secret.trim());
        }
        catch (IllegalArgumentException e)
        {
            throw new IllegalStateException(
                    "令牌密钥（token.secret）不是合法的 Base64 字符串，请改用 Base64 编码的密钥", e);
        }
        if (keyBytes.length < MIN_SECRET_BYTES)
        {
            throw new IllegalStateException(String.format(
                    "令牌密钥（token.secret）解码后仅 %d 字节，低于 HMAC-SHA 算法要求的 %d 字节（256 位），请更换为更强的密钥",
                    keyBytes.length, MIN_SECRET_BYTES));
        }
        // 由 jjwt 依据密钥长度选定 HMAC 算法，并再次执行强度校验
        return Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * 获取用户身份信息
     *
     * @return 用户信息
     */
    public LoginUser getLoginUser(HttpServletRequest request)
    {
        // 获取请求携带的令牌
        String token = getToken(request);
        if (StringUtils.isNotEmpty(token))
        {
            try
            {
                Claims claims = parseToken(token);
                // 解析对应的权限以及用户信息
                String uuid = (String) claims.get(Constants.LOGIN_USER_KEY);
                String userKey = getTokenKey(uuid);
                LoginUser user = redisCache.getCacheObject(userKey);
                return user;
            }
            catch (JwtException e)
            {
                // 令牌已过期、被篡改或签名不匹配，属于正常情况，记 warn 即可
                log.warn("解析令牌失败：{}", e.getMessage());
            }
            catch (Exception e)
            {
                log.error("获取用户信息异常'{}'", e.getMessage());
            }
        }
        return null;
    }

    /**
     * 设置用户身份信息
     */
    public void setLoginUser(LoginUser loginUser)
    {
        if (StringUtils.isNotNull(loginUser) && StringUtils.isNotEmpty(loginUser.getToken()))
        {
            refreshToken(loginUser);
        }
    }

    /**
     * 删除用户身份信息
     */
    public void delLoginUser(String token)
    {
        if (StringUtils.isNotEmpty(token))
        {
            String userKey = getTokenKey(token);
            redisCache.deleteObject(userKey);
        }
    }

    /**
     * 创建令牌
     *
     * @param loginUser 用户信息
     * @return 令牌
     */
    public String createToken(LoginUser loginUser)
    {
        String token = IdUtils.fastUUID();
        loginUser.setToken(token);
        setUserAgent(loginUser);
        refreshToken(loginUser);

        Map<String, Object> claims = new HashMap<>();
        claims.put(Constants.LOGIN_USER_KEY, token);
        return createToken(claims, loginUser.getUsername());
    }

    /**
     * 验证令牌有效期，相差不足20分钟，自动刷新缓存
     *
     * @param loginUser 登录信息
     * @return 令牌
     */
    public void verifyToken(LoginUser loginUser)
    {
        long expireTime = loginUser.getExpireTime();
        long currentTime = System.currentTimeMillis();
        if (expireTime - currentTime <= MILLIS_MINUTE_TWENTY)
        {
            refreshToken(loginUser);
        }
    }

    /**
     * 刷新令牌有效期
     *
     * @param loginUser 登录信息
     */
    public void refreshToken(LoginUser loginUser)
    {
        loginUser.setLoginTime(System.currentTimeMillis());
        loginUser.setExpireTime(loginUser.getLoginTime() + expireTime * MILLIS_MINUTE);
        // 根据uuid将loginUser缓存
        String userKey = getTokenKey(loginUser.getToken());
        redisCache.setCacheObject(userKey, loginUser, expireTime, TimeUnit.MINUTES);
    }

    /**
     * 设置用户代理信息
     *
     * @param loginUser 登录信息
     */
    public void setUserAgent(LoginUser loginUser)
    {
        String userAgent = ServletUtils.getRequest().getHeader("User-Agent");
        String ip = IpUtils.getIpAddr();
        loginUser.setIpaddr(ip);
        loginUser.setLoginLocation(AddressUtils.getRealAddressByIP(ip));
        loginUser.setBrowser(UserAgentUtils.getBrowser(userAgent));
        loginUser.setOs(UserAgentUtils.getOperatingSystem(userAgent));
    }

    /**
     * 从数据声明生成令牌
     *
     * @param claims 数据声明
     * @param username 用户名
     * @return 令牌
     */
    private String createToken(Map<String, Object> claims, String username)
    {
        // 签名与验签共用同一个 secretKey 实例，算法必然一致
        return Jwts.builder()
                .claims(claims)
                .subject(username)
                .signWith(secretKey)
                .compact();
    }

    /**
     * 从令牌中获取数据声明
     *
     * @param token 令牌
     * @return 数据声明
     */
    private Claims parseToken(String token)
    {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * 从令牌中获取用户名
     *
     * @param token 令牌
     * @return 用户名
     */
    public String getUsernameFromToken(String token)
    {
        Claims claims = parseToken(token);
        return claims.getSubject();
    }

    /**
     * 获取请求token
     *
     * @param request
     * @return token
     */
    private String getToken(HttpServletRequest request)
    {
        String token = request.getHeader(header);
        if (StringUtils.isNotEmpty(token) && token.startsWith(Constants.TOKEN_PREFIX))
        {
            token = token.replace(Constants.TOKEN_PREFIX, "");
        }
        return token;
    }

    private String getTokenKey(String uuid)
    {
        return CacheConstants.LOGIN_TOKEN_KEY + uuid;
    }
}
