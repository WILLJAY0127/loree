package com.loree.knowledge.infrastructure.web;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * {@code POST /api/v1/knowledge-links} 创建知识关联请求体
 * （对齐 API 接口设计文档 §S3.2）。
 *
 * <h3>字段</h3>
 * <ul>
 *   <li>{@code fromId} —— 关联一端，必填</li>
 *   <li>{@code toId}  —— 关联另一端，必填</li>
 * </ul>
 *
 * <h3>校验层次</h3>
 * <ul>
 *   <li>Jakarta 层：仅拦截 {@code null}（字段级 {@link NotNull}）</li>
 *   <li>业务语义（自关联 / 归档端点 / 重复关联）由
 *       {@code CreateKnowledgeLinkCommandHandler} 统一做领域前置校验，
 *       映射到 40912 / 40911 / 40910</li>
 * </ul>
 *
 * <p>不在 Request 层做"fromId != toId"校验的原因：API 设计把自关联错误
 * 归类为业务冲突（40912 / 409 Conflict）而非参数校验（40000 / 400），
 * 应由领域层统一语义生成。
 */
public record CreateKnowledgeLinkRequest(

        @NotNull(message = "fromId 不可为空")
        UUID fromId,

        @NotNull(message = "toId 不可为空")
        UUID toId
) {
}
