package com.ruoyi.framework.config.properties;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 安全配置属性（CORS 与安全响应头）
 *
 * <p>按 profile 下发：dev 允许本地来源、关闭 HSTS、CSP 使用报告模式；
 * prod 必须显式配置 CORS 白名单，HSTS 与 CSP 模式按实际部署开启。</p>
 *
 * @author ruoyi
 */
@Component
@ConfigurationProperties(prefix = "security")
public class SecurityProperties
{
    /** 跨域配置 */
    private final Cors cors = new Cors();

    /** 安全响应头配置 */
    private final Headers headers = new Headers();

    public Cors getCors()
    {
        return cors;
    }

    public Headers getHeaders()
    {
        return headers;
    }

    /**
     * 跨域配置
     */
    public static class Cors
    {
        /** 允许来源白名单（生产禁止通配符） */
        private List<String> allowedOrigins = new ArrayList<>();

        /** 允许请求头 */
        private List<String> allowedHeaders = new ArrayList<>();

        /** 允许请求方法 */
        private List<String> allowedMethods = new ArrayList<>();

        /** 是否允许携带凭证（JWT Header 模式保持 false） */
        private boolean allowCredentials = false;

        /** 暴露给前端的响应头（文件下载需放行 Content-Disposition） */
        private List<String> exposedHeaders = new ArrayList<>();

        /** 预检请求缓存时间（秒） */
        private long maxAge = 1800L;

        public List<String> getAllowedOrigins()
        {
            return allowedOrigins;
        }

        public void setAllowedOrigins(List<String> allowedOrigins)
        {
            this.allowedOrigins = allowedOrigins;
        }

        public List<String> getAllowedHeaders()
        {
            return allowedHeaders;
        }

        public void setAllowedHeaders(List<String> allowedHeaders)
        {
            this.allowedHeaders = allowedHeaders;
        }

        public List<String> getAllowedMethods()
        {
            return allowedMethods;
        }

        public void setAllowedMethods(List<String> allowedMethods)
        {
            this.allowedMethods = allowedMethods;
        }

        public boolean isAllowCredentials()
        {
            return allowCredentials;
        }

        public void setAllowCredentials(boolean allowCredentials)
        {
            this.allowCredentials = allowCredentials;
        }

        public List<String> getExposedHeaders()
        {
            return exposedHeaders;
        }

        public void setExposedHeaders(List<String> exposedHeaders)
        {
            this.exposedHeaders = exposedHeaders;
        }

        public long getMaxAge()
        {
            return maxAge;
        }

        public void setMaxAge(long maxAge)
        {
            this.maxAge = maxAge;
        }
    }

    /**
     * 安全响应头配置
     *
     * <p>X-Content-Type-Options、Referrer-Policy、Permissions-Policy、X-XSS-Protection
     * 作为固定基线在 SecurityConfig 下发；HSTS 与 CSP 因环境差异配置为可选项。</p>
     */
    public static class Headers
    {
        /** 是否启用 HSTS（仅全链路 HTTPS 环境开启） */
        private boolean hstsEnabled = false;

        /** HSTS 有效期（秒） */
        private long hstsMaxAge = 31536000L;

        /** HSTS 是否包含子域 */
        private boolean hstsIncludeSubDomains = true;

        /** CSP 模式：off / report-only / enforce */
        private String cspMode = "report-only";

        /** CSP 策略指令 */
        private String cspPolicy = "default-src 'self'; script-src 'self' 'unsafe-inline' 'unsafe-eval'; "
                + "style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:; "
                + "connect-src 'self'; frame-ancestors 'self'; object-src 'none'; base-uri 'self'";

        public boolean isHstsEnabled()
        {
            return hstsEnabled;
        }

        public void setHstsEnabled(boolean hstsEnabled)
        {
            this.hstsEnabled = hstsEnabled;
        }

        public long getHstsMaxAge()
        {
            return hstsMaxAge;
        }

        public void setHstsMaxAge(long hstsMaxAge)
        {
            this.hstsMaxAge = hstsMaxAge;
        }

        public boolean isHstsIncludeSubDomains()
        {
            return hstsIncludeSubDomains;
        }

        public void setHstsIncludeSubDomains(boolean hstsIncludeSubDomains)
        {
            this.hstsIncludeSubDomains = hstsIncludeSubDomains;
        }

        public String getCspMode()
        {
            return cspMode;
        }

        public void setCspMode(String cspMode)
        {
            this.cspMode = cspMode;
        }

        public String getCspPolicy()
        {
            return cspPolicy;
        }

        public void setCspPolicy(String cspPolicy)
        {
            this.cspPolicy = cspPolicy;
        }
    }
}
