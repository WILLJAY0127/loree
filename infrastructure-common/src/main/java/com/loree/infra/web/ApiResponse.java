package com.loree.infra.web;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/**
 * 成功响应统一结构（对齐 API 接口设计文档 §S1.3）。
 *
 * <pre>{@code
 * { "code": 200, "data": {...}, "timestamp": "2026-04-14T10:30:00Z" }
 * }</pre>
 *
 * <p>Controller 方法只需 {@code return ApiResponse.ok(data);}，{@code code} 和 {@code timestamp}
 * 由工厂方法统一填充。
 *
 * @param <T> 业务数据类型
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        int code,
        T data,
        Instant timestamp
) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(200, data, Instant.now());
    }

    public static <T> ApiResponse<T> created(T data) {
        return new ApiResponse<>(201, data, Instant.now());
    }

    public static ApiResponse<Void> noContent() {
        return new ApiResponse<>(204, null, Instant.now());
    }
}
