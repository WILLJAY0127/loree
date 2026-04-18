package com.loree.knowledge.application.query;

/**
 * 单个标签 + 使用频次 DTO（对齐 API 接口设计文档 §S3.3 GET /api/v1/tags）。
 *
 * <p>{@code usageCount} 与 {@code tag_view.usage_count} 一致：
 * 归档不递减、编辑标签时做 +/- diff，一个活跃知识点对一个标签最多贡献 1 次。
 *
 * <p>列表仅用于"标签输入推荐下拉"，前端按字母/热度提示；不暴露 {@code last_used_at}
 * 避免与 usage_count 的排序语义混淆。
 */
public record TagView(
        String tagName,
        long usageCount
) {
}
