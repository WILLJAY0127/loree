package com.loree.knowledge.infrastructure.web;

import com.loree.infra.web.ApiError;
import com.loree.infra.web.ErrorCode;
import com.loree.knowledge.domain.knowledge.KnowledgeNotFoundException;
import com.loree.knowledge.domain.knowledge.KnowledgeStateException;
import com.loree.knowledge.application.service.DepositSessionNotOpenException;
import com.loree.knowledge.domain.knowledge.UnknownProjectException;
import com.loree.knowledge.domain.link.KnowledgeLinkAlreadyExistsException;
import com.loree.knowledge.domain.link.KnowledgeLinkArchivedEndpointException;
import com.loree.knowledge.domain.link.KnowledgeLinkNotFoundException;
import com.loree.knowledge.domain.link.KnowledgeLinkSelfLoopException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * KnowledgeNetwork 领域异常的 HTTP 映射（Phase 3 / M2 块 D1 + D2）。
 *
 * <p>注册优先级高于 {@code GlobalExceptionHandler} 的 {@code DomainException} 兜底分支，
 * 把本 BC 的异常映射到精确错误码，避免落入 40999 / 409 兜底。
 *
 * <h3>映射表</h3>
 * <table border="1">
 *   <tr><th>异常</th><th>错误码</th><th>HTTP</th></tr>
 *   <tr><td>{@link UnknownProjectException}</td><td>40401 (PROJECT_NOT_FOUND)</td><td>404</td></tr>
 *   <tr><td>{@link KnowledgeNotFoundException}</td><td>40403</td><td>404</td></tr>
 *   <tr><td>{@link KnowledgeLinkNotFoundException}</td><td>40405</td><td>404</td></tr>
 *   <tr><td>{@link KnowledgeStateException}（归档态做不可用操作）</td><td>40908</td><td>409</td></tr>
 *   <tr><td>{@link KnowledgeStateException}（活跃态 restore）</td><td>40909</td><td>409</td></tr>
 *   <tr><td>{@link KnowledgeLinkAlreadyExistsException}</td><td>40910</td><td>409</td></tr>
 *   <tr><td>{@link KnowledgeLinkArchivedEndpointException}</td><td>40911</td><td>409</td></tr>
 *   <tr><td>{@link KnowledgeLinkSelfLoopException}</td><td>40912</td><td>409</td></tr>
 *   <tr><td>{@link DepositSessionNotOpenException}</td><td>40913</td><td>409</td></tr>
 * </table>
 *
 * <h3>{@link UnknownProjectException} 为什么复用 40401</h3>
 * 语义即"项目不存在"，与 M1 {@code ProjectNotFoundException} 完全等价；两者属各自 BC
 * 的本地异常类型，但对客户端而言 HTTP 错误码应保持一致，避免前端写两套分支。
 *
 * <h3>D2 为什么未映射 {@link com.loree.knowledge.domain.link.KnowledgeLinkAlreadyRemovedException}</h3>
 * 该异常不会到达 Controller —— {@code KnowledgeLinkController#removeLink} 在 try/catch
 * 中吞掉它并返回 204，以实现 DELETE 的幂等语义。
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class KnowledgeExceptionHandler {

    private static final String ACTION_RESTORE = "restore";

    @ExceptionHandler(DepositSessionNotOpenException.class)
    public ResponseEntity<ApiError> handleDepositSessionNotOpen(DepositSessionNotOpenException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("taskId", ex.taskId().toString());
        return build(ErrorCode.DEPOSIT_SESSION_NOT_OPEN, ex.getMessage(), detail);
    }

    @ExceptionHandler(KnowledgeNotFoundException.class)
    public ResponseEntity<ApiError> handleKnowledgeNotFound(KnowledgeNotFoundException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("knowledgeId", ex.knowledgeId().toString());
        return build(ErrorCode.KNOWLEDGE_NOT_FOUND, ex.getMessage(), detail);
    }

    @ExceptionHandler(UnknownProjectException.class)
    public ResponseEntity<ApiError> handleUnknownProject(UnknownProjectException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("projectId", ex.projectId().toString());
        return build(ErrorCode.PROJECT_NOT_FOUND, ex.getMessage(), detail);
    }

    @ExceptionHandler(KnowledgeLinkNotFoundException.class)
    public ResponseEntity<ApiError> handleLinkNotFound(KnowledgeLinkNotFoundException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("linkId", ex.linkId().toString());
        return build(ErrorCode.KNOWLEDGE_LINK_NOT_FOUND, ex.getMessage(), detail);
    }

    @ExceptionHandler(KnowledgeLinkSelfLoopException.class)
    public ResponseEntity<ApiError> handleLinkSelfLoop(KnowledgeLinkSelfLoopException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("knowledgeId", ex.knowledgeId().toString());
        return build(ErrorCode.KNOWLEDGE_LINK_SELF_LOOP, ex.getMessage(), detail);
    }

    @ExceptionHandler(KnowledgeLinkArchivedEndpointException.class)
    public ResponseEntity<ApiError> handleLinkArchivedEndpoint(KnowledgeLinkArchivedEndpointException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("knowledgeId", ex.knowledgeId().toString());
        return build(ErrorCode.KNOWLEDGE_LINK_ARCHIVED_ENDPOINT, ex.getMessage(), detail);
    }

    @ExceptionHandler(KnowledgeLinkAlreadyExistsException.class)
    public ResponseEntity<ApiError> handleLinkAlreadyExists(KnowledgeLinkAlreadyExistsException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("fromId", ex.fromId().toString());
        detail.put("toId", ex.toId().toString());
        return build(ErrorCode.KNOWLEDGE_LINK_ALREADY_EXISTS, ex.getMessage(), detail);
    }

    /**
     * 状态冲突：
     * <ul>
     *   <li>活跃态调 {@code restore} → 40909（"知识点未归档"）</li>
     *   <li>归档态调 {@code archive} / 编辑类 → 40908（"知识点已归档"）</li>
     * </ul>
     */
    @ExceptionHandler(KnowledgeStateException.class)
    public ResponseEntity<ApiError> handleKnowledgeState(KnowledgeStateException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("knowledgeId", ex.knowledgeId().value().toString());
        detail.put("currentlyArchived", ex.currentlyArchived());
        detail.put("attemptedAction", ex.attemptedAction());

        ErrorCode code = resolveStateCode(ex);
        return build(code, ex.getMessage(), detail);
    }

    private ErrorCode resolveStateCode(KnowledgeStateException ex) {
        if (!ex.currentlyArchived() && ACTION_RESTORE.equals(ex.attemptedAction())) {
            return ErrorCode.KNOWLEDGE_NOT_ARCHIVED;
        }
        return ErrorCode.KNOWLEDGE_ALREADY_ARCHIVED;
    }

    private ResponseEntity<ApiError> build(ErrorCode code, String message, Map<String, Object> detail) {
        ApiError body = ApiError.of(code, message, detail);
        return ResponseEntity.status(code.httpStatus()).body(body);
    }
}
