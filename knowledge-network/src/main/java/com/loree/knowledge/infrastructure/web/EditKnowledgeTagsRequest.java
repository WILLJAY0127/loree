package com.loree.knowledge.infrastructure.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * {@code PUT /api/v1/knowledge/{id}/tags} 请求体。
 *
 * <p>整体替换语义：新 {@code tags} 集合作为最终状态，Handler 内部 diff 出 added / removed。
 * 校验同 {@link CreateKnowledgeRequest#tags()}：{@code 1 ≤ size ≤ 3}。
 */
public record EditKnowledgeTagsRequest(

        @NotNull(message = "tags 不可为空")
        @NotEmpty(message = "tags 不可为空列表")
        @Size(min = 1, max = 3, message = "标签数量必须在 1~3 之间")
        List<@NotBlank(message = "标签名不可为空白")
             @Size(max = 100, message = "标签名长度不可超过 100 字符") String> tags
) {
}
