package com.loree.task.infrastructure.web;

import com.loree.infra.web.ApiError;
import com.loree.infra.web.ErrorCode;
import com.loree.task.domain.task.DueAtInPastException;
import com.loree.task.domain.task.IllegalStateTransitionException;
import com.loree.task.domain.task.TaskNotEditableException;
import com.loree.task.domain.task.TaskNotFoundException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * TaskManagement / Task 领域异常的 HTTP 映射。
 *
 * <p>在 {@code GlobalExceptionHandler}（及 {@link ProjectExceptionHandler}）之前注册，
 * 把本 BC 内 Task 相关的领域异常映射到精确错误码，避免落入 {@code DomainException}
 * 40999 / 409 兜底分支。
 *
 * <h3>映射表</h3>
 * <table border="1">
 *   <tr><th>异常</th><th>错误码</th><th>HTTP</th></tr>
 *   <tr><td>{@link DueAtInPastException}</td><td>40002</td><td>400</td></tr>
 *   <tr><td>{@link TaskNotFoundException}</td><td>40402</td><td>404</td></tr>
 *   <tr><td>{@link IllegalStateTransitionException}</td><td>40903</td><td>409</td></tr>
 *   <tr><td>{@link TaskNotEditableException}</td><td>40904</td><td>409</td></tr>
 * </table>
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TaskExceptionHandler {

    @ExceptionHandler(DueAtInPastException.class)
    public ResponseEntity<ApiError> handleDueAtInPast(DueAtInPastException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("requestedDueAt", ex.requestedDueAt().toString());
        return build(ErrorCode.TASK_DUE_AT_IN_PAST, ex.getMessage(), detail);
    }

    @ExceptionHandler(TaskNotFoundException.class)
    public ResponseEntity<ApiError> handleTaskNotFound(TaskNotFoundException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("taskId", ex.taskId().toString());
        return build(ErrorCode.TASK_NOT_FOUND, ex.getMessage(), detail);
    }

    @ExceptionHandler(IllegalStateTransitionException.class)
    public ResponseEntity<ApiError> handleIllegalStateTransition(IllegalStateTransitionException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("taskId", ex.taskId().value().toString());
        detail.put("currentStatus", ex.currentStatus().name());
        detail.put("attemptedAction", ex.attemptedAction());
        return build(ErrorCode.TASK_ILLEGAL_STATE_TRANSITION, ex.getMessage(), detail);
    }

    @ExceptionHandler(TaskNotEditableException.class)
    public ResponseEntity<ApiError> handleTaskNotEditable(TaskNotEditableException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("taskId", ex.taskId().value().toString());
        detail.put("currentStatus", ex.currentStatus().name());
        return build(ErrorCode.TASK_NOT_EDITABLE, ex.getMessage(), detail);
    }

    private ResponseEntity<ApiError> build(ErrorCode code, String message, Map<String, Object> detail) {
        ApiError body = ApiError.of(code, message, detail);
        return ResponseEntity.status(code.httpStatus()).body(body);
    }
}
