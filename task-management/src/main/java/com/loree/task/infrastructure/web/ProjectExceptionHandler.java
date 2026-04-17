package com.loree.task.infrastructure.web;

import com.loree.infra.web.ApiError;
import com.loree.infra.web.ErrorCode;
import com.loree.task.domain.project.ProjectDeletedException;
import com.loree.task.domain.project.ProjectHasTasksException;
import com.loree.task.domain.project.ProjectLimitExceededException;
import com.loree.task.domain.project.ProjectNotFoundException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * TaskManagement / Project 领域异常的 HTTP 映射。
 *
 * <p>在 {@code GlobalExceptionHandler} 之前（{@link Order#value()} 更小 = 更优先）注册，
 * 拦截四类 {@code DomainException} 子类并生成精确的错误码 / HTTP 状态，避免落入
 * {@code DomainException} 兜底分支的 40999 / 409。
 *
 * <h3>映射表</h3>
 * <table border="1">
 *   <tr><th>异常</th><th>错误码</th><th>HTTP</th></tr>
 *   <tr><td>{@link ProjectNotFoundException}</td><td>40401</td><td>404</td></tr>
 *   <tr><td>{@link ProjectDeletedException}</td><td>40404</td><td>404</td></tr>
 *   <tr><td>{@link ProjectLimitExceededException}</td><td>40901</td><td>409</td></tr>
 *   <tr><td>{@link ProjectHasTasksException}</td><td>40902</td><td>409</td></tr>
 * </table>
 *
 * <p>放在 task BC 的 infrastructure.web 下，紧邻 {@link ProjectController}：
 * BC 内聚地拥有自己的错误码映射，不污染公共基础设施。
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ProjectExceptionHandler {

    @ExceptionHandler(ProjectNotFoundException.class)
    public ResponseEntity<ApiError> handleProjectNotFound(ProjectNotFoundException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("projectId", ex.projectId().toString());
        return build(ErrorCode.PROJECT_NOT_FOUND, ex.getMessage(), detail);
    }

    @ExceptionHandler(ProjectDeletedException.class)
    public ResponseEntity<ApiError> handleProjectDeleted(ProjectDeletedException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("projectId", ex.projectId().value().toString());
        return build(ErrorCode.PROJECT_DELETED, ex.getMessage(), detail);
    }

    @ExceptionHandler(ProjectLimitExceededException.class)
    public ResponseEntity<ApiError> handleProjectLimit(ProjectLimitExceededException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("limit", ex.limit());
        detail.put("currentCount", ex.currentCount());
        return build(ErrorCode.PROJECT_LIMIT_EXCEEDED, ex.getMessage(), detail);
    }

    @ExceptionHandler(ProjectHasTasksException.class)
    public ResponseEntity<ApiError> handleProjectHasTasks(ProjectHasTasksException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("projectId", ex.projectId().toString());
        return build(ErrorCode.PROJECT_HAS_TASKS, ex.getMessage(), detail);
    }

    private ResponseEntity<ApiError> build(ErrorCode code, String message, Map<String, Object> detail) {
        ApiError body = ApiError.of(code, message, detail);
        return ResponseEntity.status(code.httpStatus()).body(body);
    }
}
