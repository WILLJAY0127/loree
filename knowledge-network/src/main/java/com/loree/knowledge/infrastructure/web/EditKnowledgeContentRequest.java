package com.loree.knowledge.infrastructure.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * {@code PUT /api/v1/knowledge/{id}/content} 请求体。
 *
 * <p>同 {@link CreateKnowledgeRequest#content()}：必填、非空白、≤ 10000 字符。
 * Handler 端 {@code KnowledgeContent.of} 会做 trim + 上限再校验。
 */
public record EditKnowledgeContentRequest(

        @NotBlank(message = "知识点内容不可为空白")
        @Size(max = 10000, message = "知识点内容长度不可超过 10000 字符")
        String content
) {
}
