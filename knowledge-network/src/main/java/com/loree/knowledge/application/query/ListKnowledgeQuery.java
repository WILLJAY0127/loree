package com.loree.knowledge.application.query;

import com.loree.shared.cqrs.Query;

import java.util.UUID;

/**
 * 分页查询知识点列表（对齐 API 接口设计文档 §S3.3）。
 *
 * <h3>筛选语义</h3>
 * <ul>
 *   <li>{@code projectId} —— 按项目筛选；{@code null} 表示跨项目</li>
 *   <li>{@code taskId} —— 按关联任务筛选；{@code null} 表示不过滤。注意：独立创建的知识点
 *       {@code task_id} 为 NULL，本过滤不覆盖它们；若需要"只看独立知识点"需扩展专用入口</li>
 *   <li>{@code priority} —— P1 / P2 / P3 字符串；{@code null} 不过滤</li>
 *   <li>{@code tag} —— 精确匹配单个标签名（JSONB {@code @>} 查询）；{@code null} 不过滤</li>
 *   <li>{@code isArchived} —— 归档状态；{@code null} 由 Handler 填入默认值 {@code false}</li>
 * </ul>
 *
 * <h3>分页</h3>
 * <ul>
 *   <li>{@code page} —— 0-based 页码；Handler 端会校验非负</li>
 *   <li>{@code size} —— 每页大小；默认 20，上限 100（防止一次拉太多导致内存 / 网络压力）</li>
 * </ul>
 *
 * <p>Handler 读 {@code knowledge_list_view}，不触达聚合与事件存储。
 */
public record ListKnowledgeQuery(
        UUID projectId,
        UUID taskId,
        String priority,
        String tag,
        Boolean isArchived,
        int page,
        int size
) implements Query<KnowledgePageView<KnowledgeListItem>> {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public ListKnowledgeQuery {
        if (page < 0) {
            throw new IllegalArgumentException("page 必须 >= 0，当前 " + page);
        }
        if (size <= 0) {
            throw new IllegalArgumentException("size 必须 > 0，当前 " + size);
        }
        if (size > MAX_SIZE) {
            throw new IllegalArgumentException("size 不可超过 " + MAX_SIZE + "，当前 " + size);
        }
    }
}
