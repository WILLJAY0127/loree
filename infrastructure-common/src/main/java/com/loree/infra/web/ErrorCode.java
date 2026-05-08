package com.loree.infra.web;

import org.springframework.http.HttpStatus;

/**
 * 统一错误码（对齐 API 接口设计文档 §S7）。
 *
 * <p>错误码为 5 位整数，格式：{@code {HTTP状态码前缀}{模块}{序号}}。
 * M1.3 登记了基础平台所需的通用与权限类错误码；M2.1 追加 TaskManagement 的 Project 相关错误码
 * （40401 / 40404 / 40901 / 40902）；M2.2 追加 Task 相关错误码（40002 …）；
 * Phase 3 / M2 追加 Knowledge 相关错误码（40403 / 40908 / 40909）；
 * Phase 3 / M2 块 D2 追加 KnowledgeLink 相关错误码（40405 / 40910 / 40911 / 40912）；
 * 后续 M3 / M4 会继续扩展。
 *
 * <h3>分区</h3>
 * <ul>
 *   <li>400xx — 参数校验失败（HTTP 400）</li>
 *   <li>403xx — 权限 / 角色相关（HTTP 403）</li>
 *   <li>404xx — 资源不存在（HTTP 404）</li>
 *   <li>409xx — 业务冲突 / 乐观锁（HTTP 409）</li>
 *   <li>500xx — 未知内部错误（HTTP 500）</li>
 * </ul>
 */
public enum ErrorCode {

    // --- 通用参数错误 400xx ---
    VALIDATION_FAILED(40000, HttpStatus.BAD_REQUEST),
    TASK_DUE_AT_IN_PAST(40002, HttpStatus.BAD_REQUEST),
    REVIEW_NOT_YET_DUE(40010, HttpStatus.BAD_REQUEST),
    REVIEW_ALREADY_COMPLETED_TODAY(40011, HttpStatus.BAD_REQUEST),
    REQUEST_BODY_UNREADABLE(40099, HttpStatus.BAD_REQUEST),

    // --- 权限 403xx ---
    ROLE_NOT_ALLOWED(40301, HttpStatus.FORBIDDEN),
    ROLE_HEADER_MISSING(40302, HttpStatus.FORBIDDEN),
    P1_MODULE_DISABLED(40303, HttpStatus.FORBIDDEN),

    // --- 资源不存在 404xx（TaskManagement / KnowledgeNetwork） ---
    PROJECT_NOT_FOUND(40401, HttpStatus.NOT_FOUND),
    TASK_NOT_FOUND(40402, HttpStatus.NOT_FOUND),
    KNOWLEDGE_NOT_FOUND(40403, HttpStatus.NOT_FOUND),
    PROJECT_DELETED(40404, HttpStatus.NOT_FOUND),
    KNOWLEDGE_LINK_NOT_FOUND(40405, HttpStatus.NOT_FOUND),
    REVIEW_SCHEDULE_NOT_FOUND(40406, HttpStatus.NOT_FOUND),

    // --- 业务冲突 409xx ---
    CONCURRENCY_CONFLICT(40900, HttpStatus.CONFLICT),
    PROJECT_LIMIT_EXCEEDED(40901, HttpStatus.CONFLICT),
    PROJECT_HAS_TASKS(40902, HttpStatus.CONFLICT),
    TASK_ILLEGAL_STATE_TRANSITION(40903, HttpStatus.CONFLICT),
    TASK_NOT_EDITABLE(40904, HttpStatus.CONFLICT),
    KNOWLEDGE_ALREADY_ARCHIVED(40908, HttpStatus.CONFLICT),
    KNOWLEDGE_NOT_ARCHIVED(40909, HttpStatus.CONFLICT),
    KNOWLEDGE_LINK_ALREADY_EXISTS(40910, HttpStatus.CONFLICT),
    KNOWLEDGE_LINK_ARCHIVED_ENDPOINT(40911, HttpStatus.CONFLICT),
    KNOWLEDGE_LINK_SELF_LOOP(40912, HttpStatus.CONFLICT),
    /** 沉淀会话不存在或已关闭（未验收通过 / 已确认结束）。 */
    DEPOSIT_SESSION_NOT_OPEN(40913, HttpStatus.CONFLICT),
    DOMAIN_RULE_VIOLATION(40999, HttpStatus.CONFLICT),

    // --- 未知 500xx ---
    INTERNAL_ERROR(50000, HttpStatus.INTERNAL_SERVER_ERROR);

    private final int code;
    private final HttpStatus httpStatus;

    ErrorCode(int code, HttpStatus httpStatus) {
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public int code() {
        return code;
    }

    public HttpStatus httpStatus() {
        return httpStatus;
    }
}
