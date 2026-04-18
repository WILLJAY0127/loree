package com.loree.knowledge.infrastructure.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * {@code PUT /api/v1/knowledge/{id}/priority} 请求体。
 *
 * <p>Web 入口恒为 {@code source = MANUAL}；{@code AUTO} 由 M3 ReviewScheduling
 * 通过内部命令回写，不经本端点。
 */
public record EditKnowledgePriorityRequest(

        @NotBlank(message = "priority 不可为空")
        @Pattern(regexp = "P[123]", message = "priority 只能是 P1 / P2 / P3")
        String priority
) {
}
