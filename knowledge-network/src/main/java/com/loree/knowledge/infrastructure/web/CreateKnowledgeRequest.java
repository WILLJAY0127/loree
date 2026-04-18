package com.loree.knowledge.infrastructure.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * {@code POST /api/v1/knowledge} 独立创建知识点请求体（对齐 API 接口设计文档 §S3.1）。
 *
 * <h3>校验规则</h3>
 * <ul>
 *   <li>{@code projectId} —— 必填；是否真实存在由 Handler 端的
 *       {@code ProjectExistenceChecker} 校验，不存在抛 40401</li>
 *   <li>{@code content} —— 必填、非空白、≤ 10000 字符（与 {@code KnowledgeContent.MAX_LENGTH} 对齐）</li>
 *   <li>{@code tags} —— 必填、{@code 1 ≤ size ≤ 3}；每个标签名由 {@code Tag} VO 再校验（≤ 100 字符）</li>
 *   <li>{@code priority} —— 必填、值 ∈ {P1, P2, P3}（正则兜底 + {@code Priority.of} 解析）</li>
 * </ul>
 *
 * <p>内层 VO（{@code KnowledgeContent} / {@code TagSet} / {@code Priority}）的构造器
 * 做深防御，Web 层 Jakarta Validation 只提前拦截最常见的格式错误。
 */
public record CreateKnowledgeRequest(

        @NotNull(message = "projectId 不可为空")
        UUID projectId,

        @NotBlank(message = "知识点内容不可为空白")
        @Size(max = 10000, message = "知识点内容长度不可超过 10000 字符")
        String content,

        @NotNull(message = "tags 不可为空")
        @NotEmpty(message = "tags 不可为空列表")
        @Size(min = 1, max = 3, message = "标签数量必须在 1~3 之间")
        List<@NotBlank(message = "标签名不可为空白")
             @Size(max = 100, message = "标签名长度不可超过 100 字符") String> tags,

        @NotBlank(message = "priority 不可为空")
        @Pattern(regexp = "P[123]", message = "priority 只能是 P1 / P2 / P3")
        String priority
) {
}
