package com.loree.infra.web;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/**
 * 错误响应统一结构（对齐 API 接口设计文档 §S1.3 / §S7.3）。
 *
 * <pre>{@code
 * {
 *   "code": 40905,
 *   "message": "非法状态流转：当前状态 TODO 不允许执行 approve 操作",
 *   "detail": { "currentStatus": "TODO", ... },
 *   "timestamp": "2026-04-14T10:30:00Z"
 * }
 * }</pre>
 *
 * <p>{@code detail} 可选，仅当上下文需要携带结构化补充信息（如当前状态、允许的操作集）时填充。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
        int code,
        String message,
        Map<String, Object> detail,
        Instant timestamp
) {

    public static ApiError of(ErrorCode errorCode, String message) {
        return new ApiError(errorCode.code(), message, null, Instant.now());
    }

    public static ApiError of(ErrorCode errorCode, String message, Map<String, Object> detail) {
        return new ApiError(errorCode.code(), message, detail, Instant.now());
    }
}
