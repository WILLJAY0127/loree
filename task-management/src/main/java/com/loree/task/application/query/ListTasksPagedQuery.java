package com.loree.task.application.query;

import com.loree.infra.web.PageView;
import com.loree.shared.cqrs.Query;

import java.util.List;
import java.util.UUID;

/**
 * 任务列表分页查询（对齐 API 接口设计文档 §S2.4 {@code GET /api/v1/tasks}）。
 *
 * <h3>过滤参数（全部可选）</h3>
 * <ul>
 *   <li>{@code projectId} —— 按项目筛选；{@code null} = 跨所有项目</li>
 *   <li>{@code statuses} —— 按状态筛选，spec 支持 {@code "TODO,IN_PROGRESS"} 多值；
 *       {@code null} 或空列表 = 不过滤</li>
 *   <li>{@code isCarriedOver} —— 仅顺延任务；{@code null} = 不过滤</li>
 * </ul>
 *
 * <h3>排序与分页</h3>
 * <ul>
 *   <li>排序：spec 默认 {@code createdAt,desc}；当前实现按 {@code updated_at DESC}
 *       （与 {@link ListTasksQuery} 保持一致，业务侧最近变更靠前最常用）。
 *       {@code sortField} 字段保留供后续扩展，目前仅在白名单内 {@code "createdAt" /
 *       "updatedAt"} 之间切换，其余值回退到 updatedAt。</li>
 *   <li>分页：{@code page} ≥ 0，{@code size} ∈ [1, 100]</li>
 * </ul>
 */
public record ListTasksPagedQuery(
        UUID projectId,
        List<String> statuses,
        Boolean isCarriedOver,
        int page,
        int size,
        String sortField,
        boolean sortDesc
) implements Query<PageView<TaskBoardView>> {

    public static final int MIN_PAGE = 0;
    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = 100;

    public ListTasksPagedQuery {
        if (page < MIN_PAGE) {
            throw new IllegalArgumentException("page 不可为负: " + page);
        }
        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new IllegalArgumentException(
                    "size 必须在 [%d, %d] 之间: %d".formatted(MIN_SIZE, MAX_SIZE, size));
        }
    }
}
