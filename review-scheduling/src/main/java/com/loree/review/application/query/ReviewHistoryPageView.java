package com.loree.review.application.query;

import java.util.List;

/**
 * 复习历史分页响应（{@code GET /api/v1/reviews/history}）。
 *
 * <h3>字段</h3>
 * <ul>
 *   <li>{@code content} —— 当页内容</li>
 *   <li>{@code page} —— 当前页码（0-based）</li>
 *   <li>{@code size} —— 每页大小</li>
 *   <li>{@code totalElements} —— 满足过滤条件的总条数</li>
 *   <li>{@code totalPages} —— 派生字段；按 {@code ceil(totalElements / size)} 计算，
 *       与 spec §S4.2 一致；{@code size <= 0} 时为 0 以避免除零</li>
 * </ul>
 */
public record ReviewHistoryPageView(
        List<ReviewHistoryItemView> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public static ReviewHistoryPageView of(List<ReviewHistoryItemView> content,
                                           int page,
                                           int size,
                                           long totalElements) {
        int totalPages = size <= 0 ? 0 : (int) ((totalElements + size - 1) / size);
        return new ReviewHistoryPageView(content, page, size, totalElements, totalPages);
    }
}
