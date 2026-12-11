package com.ruoyi.framework.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.CacheControl;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import com.ruoyi.common.config.RuoYiConfig;
import com.ruoyi.common.constant.Constants;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.framework.config.properties.SecurityProperties;
import com.ruoyi.framework.interceptor.RepeatSubmitInterceptor;

/**
 * 通用配置
 * 
 * @author ruoyi
 */
@Configuration
public class ResourcesConfig implements WebMvcConfigurer
{
    @Autowired
    private RepeatSubmitInterceptor repeatSubmitInterceptor;

    @Autowired
    private SecurityProperties securityProperties;

    @Autowired
    private Environment environment;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry)
    {
        /** 本地文件上传路径 */
        registry.addResourceHandler(Constants.RESOURCE_PREFIX + "/**")
                .addResourceLocations("file:" + RuoYiConfig.getProfile() + "/");

        /** swagger配置 */
        registry.addResourceHandler("/swagger-ui/**")
                .addResourceLocations("classpath:/META-INF/resources/webjars/springfox-swagger-ui/")
                .setCacheControl(CacheControl.maxAge(5, TimeUnit.HOURS).cachePublic());
    }

    /**
     * 自定义拦截规则
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry)
    {
        registry.addInterceptor(repeatSubmitInterceptor).addPathPatterns("/**");
    }

    /**
     * 跨域配置
     *
     * <p>来源白名单按 profile 从 {@link SecurityProperties} 读取，不再硬编码通配符。
     * 生产环境若未配置白名单或白名单中包含通配符，直接终止启动（fail-fast），
     * 避免带着全开放 CORS 上线。</p>
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource()
    {
        SecurityProperties.Cors properties = securityProperties.getCors();
        List<String> allowedOrigins = normalizeList(properties.getAllowedOrigins());

        boolean prod = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (prod)
        {
            if (allowedOrigins.isEmpty() || allowedOrigins.contains("*"))
            {
                throw new IllegalStateException("生产环境必须配置 security.cors.allowed-origins 显式域名白名单，禁止留空或使用通配符");
            }
            if (properties.isAllowCredentials() && allowedOrigins.contains("*"))
            {
                throw new IllegalStateException("allow-credentials=true 不能与通配符 Origin 共存");
            }
        }
        // 非生产环境未配置时回退到本地开发来源，保证 dev 零回归
        if (allowedOrigins.isEmpty())
        {
            allowedOrigins = Arrays.asList("http://localhost", "http://localhost:80", "http://localhost:8080",
                    "http://127.0.0.1", "http://127.0.0.1:80", "http://127.0.0.1:8080");
        }

        CorsConfiguration config = new CorsConfiguration();
        // 设置访问源地址（显式白名单，不使用 addAllowedOriginPattern("*")）
        allowedOrigins.forEach(config::addAllowedOrigin);
        // 设置访问源请求头
        List<String> allowedHeaders = normalizeList(properties.getAllowedHeaders());
        if (!allowedHeaders.isEmpty())
        {
            allowedHeaders.forEach(config::addAllowedHeader);
        }
        // 设置访问源请求方法
        List<String> allowedMethods = normalizeList(properties.getAllowedMethods());
        if (!allowedMethods.isEmpty())
        {
            allowedMethods.forEach(config::addAllowedMethod);
        }
        // 是否允许携带凭证
        config.setAllowCredentials(properties.isAllowCredentials());
        // 显式暴露响应头（文件下载需读取 Content-Disposition）
        List<String> exposedHeaders = normalizeList(properties.getExposedHeaders());
        if (!exposedHeaders.isEmpty())
        {
            exposedHeaders.forEach(config::addExposedHeader);
        }
        // 预检有效期
        config.setMaxAge(properties.getMaxAge());
        // 添加映射路径，拦截一切请求
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        // 返回 CorsConfigurationSource，由 SecurityConfig 的 http.cors() 单一注册，避免过滤器重复执行
        return source;
    }

    /**
     * 去空白并剔除空串，避免 YAML 逗号分隔配置带入空元素
     */
    private List<String> normalizeList(List<String> source)
    {
        List<String> result = new ArrayList<String>();
        if (source == null)
        {
            return result;
        }
        for (String item : source)
        {
            if (StringUtils.isNotEmpty(item) && StringUtils.isNotEmpty(item.trim()))
            {
                result.add(item.trim());
            }
        }
        return result;
    }
}