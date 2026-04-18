package com.loree.infra.web;

import com.loree.shared.domain.DomainException;
import com.loree.shared.eventsourcing.ConcurrencyConflictException;
import com.loree.shared.security.RoleAccessDeniedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 全局异常处理器。
 *
 * <p>职责：把所有受控的领域异常 / 框架异常 / 未知异常统一翻译成
 * {@link ApiError} 响应体 + 合适的 HTTP 状态码，满足 API 接口设计文档 §S1.3 与 §S7 的契约。
 *
 * <h3>处理优先级（由具体到抽象）</h3>
 * <ol>
 *   <li>{@link MissingRoleHeaderException} → 40302 / 403</li>
 *   <li>{@link RoleAccessDeniedException} → 40301 / 403</li>
 *   <li>{@link ConcurrencyConflictException} → 40900 / 409</li>
 *   <li>{@link DomainException}（兜底业务异常） → 40999 / 409</li>
 *   <li>{@link MethodArgumentNotValidException} → 40000 / 400（@Valid 校验失败）</li>
 *   <li>{@link IllegalArgumentException} → 40000 / 400（Query/VO 构造期参数校验）</li>
 *   <li>{@link HttpMessageNotReadableException} → 40099 / 400（JSON 解析失败）</li>
 *   <li>{@link NoHandlerFoundException} → 404（路径不存在）</li>
 *   <li>{@link Exception}（最终兜底） → 50000 / 500，日志记录全栈</li>
 * </ol>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MissingRoleHeaderException.class)
    public ResponseEntity<ApiError> handleMissingRoleHeader(MissingRoleHeaderException ex) {
        return build(ErrorCode.ROLE_HEADER_MISSING, ex.getMessage(), null);
    }

    @ExceptionHandler(RoleAccessDeniedException.class)
    public ResponseEntity<ApiError> handleRoleDenied(RoleAccessDeniedException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("currentRole", ex.currentRole().name());
        return build(ErrorCode.ROLE_NOT_ALLOWED, ex.getMessage(), detail);
    }

    @ExceptionHandler(ConcurrencyConflictException.class)
    public ResponseEntity<ApiError> handleConcurrency(ConcurrencyConflictException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("aggregateType", ex.aggregateType());
        detail.put("aggregateId", ex.aggregateId().toString());
        detail.put("expectedVersion", ex.expectedVersion());
        detail.put("actualVersion", ex.actualVersion());
        return build(ErrorCode.CONCURRENCY_CONFLICT, ex.getMessage(), detail);
    }

    /**
     * 领域异常兜底：未被前面具体类型捕获的所有 {@link DomainException} 子类。
     */
    @ExceptionHandler(DomainException.class)
    public ResponseEntity<ApiError> handleDomain(DomainException ex) {
        log.warn("领域规则违反: {}", ex.getMessage());
        return build(ErrorCode.DOMAIN_RULE_VIOLATION, ex.getMessage(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
        List<String> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> "%s: %s".formatted(fe.getField(), fe.getDefaultMessage()))
                .collect(Collectors.toList());
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("fieldErrors", fieldErrors);
        return build(ErrorCode.VALIDATION_FAILED, "请求参数校验失败", detail);
    }

    /**
     * Query record 构造期 / 值对象构造期的 {@link IllegalArgumentException}。
     *
     * <p>典型来源：{@code ListTagsQuery.limit <= 0}、{@code GetKnowledgeRecommendationsQuery.limit > 50}
     * 等参数边界校验；值对象（{@code Priority.of("P4")}）也经由此处返回 400 给前端，
     * 避免"错误参数 → 500"对调用方造成误导。
     *
     * <p>WARN 级日志保留异常消息，便于区分"编程错误"与"用户输入错误"。
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("非法参数: {}", ex.getMessage());
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("reason", ex.getMessage());
        return build(ErrorCode.VALIDATION_FAILED, ex.getMessage(), detail);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException ex) {
        return build(ErrorCode.REQUEST_BODY_UNREADABLE,
                "请求体 JSON 解析失败：%s".formatted(mostSpecific(ex.getMessage())), null);
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(NoHandlerFoundException ex) {
        ApiError body = new ApiError(
                HttpStatus.NOT_FOUND.value(),
                "未找到路径：%s %s".formatted(ex.getHttpMethod(), ex.getRequestURL()),
                null,
                java.time.Instant.now());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnknown(Exception ex) {
        log.error("未处理异常", ex);
        return build(ErrorCode.INTERNAL_ERROR,
                "服务器内部错误，请稍后重试或联系管理员", null);
    }

    private ResponseEntity<ApiError> build(ErrorCode code, String message, Map<String, Object> detail) {
        ApiError body = ApiError.of(code, message, detail);
        return ResponseEntity.status(code.httpStatus()).body(body);
    }

    private String mostSpecific(String raw) {
        if (raw == null) return "无法解析 JSON";
        int idx = raw.indexOf('\n');
        return idx > 0 ? raw.substring(0, idx) : raw;
    }
}
