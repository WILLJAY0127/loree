package com.loree.knowledge.application.query;

/**
 * 知识点详情页展示的复习笔记条目（M3 写入 {@code knowledge_detail_view.review_notes} JSON 数组）。
 */
public record KnowledgeReviewNoteItem(
        String date,
        String mastery,
        String note
) {
}
