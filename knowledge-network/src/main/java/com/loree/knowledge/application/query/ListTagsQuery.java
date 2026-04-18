package com.loree.knowledge.application.query;

import com.loree.shared.cqrs.Query;

import java.util.List;

/**
 * 全局标签列表查询（对齐 API 接口设计文档 §S3.3 GET /api/v1/tags）。
 *
 * <h3>筛选语义</h3>
 * <ul>
 *   <li>{@code keyword} —— 标签名前缀模糊匹配（不区分大小写）；{@code null} / 空串表示不过滤</li>
 *   <li>{@code limit} —— 返回条数上限；默认 20，上限 {@value #MAX_LIMIT}，下限 1</li>
 * </ul>
 *
 * <h3>排序</h3>
 * <ul>
 *   <li>{@code usage_count DESC} 降序（热门标签优先）</li>
 *   <li>次序 {@code tag_name ASC} 字母序（tie-break，结果稳定）</li>
 * </ul>
 *
 * <p>Handler 读 {@code tag_view}，不触达聚合与事件存储。
 */
public record ListTagsQuery(
        String keyword,
        int limit
) implements Query<List<TagView>> {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;

    public ListTagsQuery {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit 必须 > 0，当前 " + limit);
        }
        if (limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit 不可超过 " + MAX_LIMIT + "，当前 " + limit);
        }
    }
}
