package com.ruoyi.framework.web.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import com.ruoyi.common.constant.HttpStatus;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.text.Convert;
import com.ruoyi.common.exception.base.BaseException;
import com.ruoyi.common.exception.DemoModeException;
import com.ruoyi.common.exception.GlobalException;
import com.ruoyi.common.exception.IdempotentException;
import com.ruoyi.common.exception.RateLimitExceedException;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.exception.UtilException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.html.EscapeUtil;
import com.ruoyi.common.utils.uuid.IdUtils;

/**
 * 全局异常处理器
 *
 * <p>安全约定：系统级异常（RuntimeException / Exception）的原始信息
 * （SQL 片段、表名列名、类名、内部路径等）一律只写入服务端日志，
 * 响应体仅返回通用提示与追踪号（traceId），便于用户反馈后定位日志。</p>
 *
 * @author ruoyi
 */
@RestControllerAdvice
public class GlobalExceptionHandler
{
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 系统异常的统一提示语，不包含任何内部细节 */
    private static final String SYSTEM_ERROR_MSG = "系统异常，请联系管理员";

    /** 响应体中追踪号的字段名 */
    private static final String TRACE_ID_TAG = "traceId";

    /**
     * 权限校验异常
     */
    @ExceptionHandler(AccessDeniedException.class)
    public AjaxResult handleAccessDeniedException(AccessDeniedException e, HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        log.error("请求地址'{}',权限校验失败'{}'", requestURI, e.getMessage());
        return AjaxResult.error(HttpStatus.FORBIDDEN, "没有权限，请联系管理员授权");
    }

    /**
     * 请求方式不支持
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public AjaxResult handleHttpRequestMethodNotSupported(HttpRequestMethodNotSupportedException e,
            HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        log.error("请求地址'{}',不支持'{}'请求", requestURI, e.getMethod());
        return AjaxResult.error(e.getMessage());
    }

    /**
     * 业务异常
     *
     * <p>业务异常文案由开发人员编写，本身不包含内部细节，允许原样返回给前端。</p>
     */
    @ExceptionHandler(ServiceException.class)
    public AjaxResult handleServiceException(ServiceException e, HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        String traceId = IdUtils.fastSimpleUUID();
        log.error("请求地址'{}',业务异常, traceId={}", requestURI, traceId, e);
        Integer code = e.getCode();
        AjaxResult ajax = StringUtils.isNotNull(code) ? AjaxResult.error(code, e.getMessage())
                : AjaxResult.error(e.getMessage());
        ajax.put(TRACE_ID_TAG, traceId);
        return ajax;
    }

    /**
     * 限流命中异常
     *
     * <p>映射为 HTTP 429 并写入 Retry-After（秒），前端可按该值退避重试。
     * 保留中文提示，避免用户只看到「系统异常」。</p>
     */
    @ExceptionHandler(RateLimitExceedException.class)
    public AjaxResult handleRateLimitExceedException(RateLimitExceedException e, HttpServletRequest request,
            HttpServletResponse response)
    {
        String requestURI = request.getRequestURI();
        log.warn("请求地址'{}',限流命中,重试等待{}秒:{}", requestURI, e.getRetryAfter(), e.getMessage());
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS);
        response.setHeader("Retry-After", String.valueOf(e.getRetryAfter()));
        return AjaxResult.error(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
    }

    /**
     * 幂等冲突异常
     *
     * <p>同一幂等键重复提交映射为 HTTP 409，表示资源状态冲突而非系统错误。</p>
     */
    @ExceptionHandler(IdempotentException.class)
    public AjaxResult handleIdempotentException(IdempotentException e, HttpServletRequest request,
            HttpServletResponse response)
    {
        String requestURI = request.getRequestURI();
        log.warn("请求地址'{}',幂等冲突:{}", requestURI, e.getMessage());
        response.setStatus(HttpStatus.CONFLICT);
        return AjaxResult.error(HttpStatus.CONFLICT, e.getMessage());
    }

    /**
     * 用户可见的业务提示类异常
     *
     * <p>这三类异常的文案均由开发人员编写，属于要展示给用户的提示，允许原样返回：</p>
     * <ul>
     *   <li>{@link BaseException} —— UserException 家族（验证码错误/已失效、用户不存在、
     *       密码错误、密码重试超限、IP 黑名单）与 FileException 家族（文件大小/名称超限）</li>
     *   <li>{@link UtilException} —— 工具类校验提示（参数不合规、Excel 标题行为空等）</li>
     *   <li>{@link GlobalException} —— 全局异常，其 message 为用户提示、detailMessage 为内部明细</li>
     * </ul>
     *
     * <p>注意：这些异常都不属于 ServiceException 体系，若不在此处单独处理，
     * 会落到下面的 RuntimeException 兜底分支而被统一替换成「系统异常」，
     * 导致用户看不到「验证码错误」「密码错误」这类关键提示。</p>
     */
    @ExceptionHandler({ BaseException.class, UtilException.class, GlobalException.class })
    public AjaxResult handleUserVisibleException(RuntimeException e, HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        String traceId = IdUtils.fastSimpleUUID();
        log.error("请求地址'{}',业务提示异常, traceId={}", requestURI, traceId, e);
        String message = StringUtils.isNotEmpty(e.getMessage()) ? e.getMessage() : SYSTEM_ERROR_MSG;
        AjaxResult ajax = AjaxResult.error(message);
        ajax.put(TRACE_ID_TAG, traceId);
        return ajax;
    }

    /**
     * 请求路径中缺少必需的路径变量
     */
    @ExceptionHandler(MissingPathVariableException.class)
    public AjaxResult handleMissingPathVariableException(MissingPathVariableException e, HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        log.error("请求路径中缺少必需的路径变量'{}',发生系统异常.", requestURI, e);
        return AjaxResult.error(String.format("请求路径中缺少必需的路径变量[%s]", e.getVariableName()));
    }

    /**
     * 请求参数类型不匹配
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public AjaxResult handleMethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException e,
            HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        String value = Convert.toStr(e.getValue());
        if (StringUtils.isNotEmpty(value))
        {
            value = EscapeUtil.clean(value);
        }
        log.error("请求参数类型不匹配'{}',发生系统异常.", requestURI, e);
        return AjaxResult.error(String.format("请求参数类型不匹配，参数[%s]要求类型为：'%s'，但输入值为：'%s'", e.getName(),
                e.getRequiredType().getName(), value));
    }

    /**
     * 拦截未知的运行时异常
     *
     * <p>不回显原始异常信息，仅返回通用提示与追踪号。</p>
     */
    @ExceptionHandler(RuntimeException.class)
    public AjaxResult handleRuntimeException(RuntimeException e, HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        String traceId = IdUtils.fastSimpleUUID();
        log.error("请求地址'{}',发生未知异常, traceId={}", requestURI, traceId, e);
        return systemError(traceId);
    }

    /**
     * 系统异常
     *
     * <p>不回显原始异常信息，仅返回通用提示与追踪号。</p>
     */
    @ExceptionHandler(Exception.class)
    public AjaxResult handleException(Exception e, HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        String traceId = IdUtils.fastSimpleUUID();
        log.error("请求地址'{}',发生系统异常, traceId={}", requestURI, traceId, e);
        return systemError(traceId);
    }

    /**
     * 自定义验证异常
     */
    @ExceptionHandler(BindException.class)
    public AjaxResult handleBindException(BindException e)
    {
        log.error(e.getMessage(), e);
        String message = e.getAllErrors().get(0).getDefaultMessage();
        return AjaxResult.error(message);
    }

    /**
     * 自定义验证异常
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Object handleMethodArgumentNotValidException(MethodArgumentNotValidException e)
    {
        log.error(e.getMessage(), e);
        String message = e.getBindingResult().getFieldError().getDefaultMessage();
        return AjaxResult.error(message);
    }

    /**
     * 演示模式异常
     */
    @ExceptionHandler(DemoModeException.class)
    public AjaxResult handleDemoModeException(DemoModeException e)
    {
        return AjaxResult.error("演示模式，不允许操作");
    }

    /**
     * 构造系统异常响应
     *
     * @param traceId 追踪号，用于在服务端日志中定位原始异常
     * @return 响应结果
     */
    private AjaxResult systemError(String traceId)
    {
        AjaxResult ajax = AjaxResult.error(String.format("%s（追踪号：%s）", SYSTEM_ERROR_MSG, traceId));
        ajax.put(TRACE_ID_TAG, traceId);
        return ajax;
    }
}
