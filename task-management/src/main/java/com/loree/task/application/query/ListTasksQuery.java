package com.loree.task.application.query;

import com.loree.shared.cqrs.Query;
import com.loree.task.domain.task.TaskStatus;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 列出某项目下的任务看板条目。
 *
 * <h3>参数</h3>
 * <ul>
 *   <li>{@code projectId} —— 必填，看板天然按项目聚合；跨项目的视图由前端多次查询拼装</li>
 *   <li>{@code status} —— 可选过滤；{@code null} 表示"不过滤，全部返回"</li>
 * </ul>
 *
 * <p>结果按 {@code updated_at DESC} 排序（命中 {@code idx_task_board_view} 族索引
 * 的隐式 PK + 覆盖扫描）。M2.2 阶段单用户 × 单项目任务量级有限，不做分页。
 *
 * <p>返回空列表而非抛异常 —— "项目下没有任务"不是错误场景。
 * 若上游希望区分"项目不存在"与"项目下无任务"，应通过 {@code GetProjectByIdQuery}
 * 事先校验项目存在性。
 */
public record ListTasksQuery(UUID projectId, TaskStatus status) implements Query<List<TaskBoardView>> {

    public ListTasksQuery {
        Objects.requireNonNull(projectId, "ListTasksQuery.projectId 不可为 null");
    }

    /**
     * 便捷构造：不按状态过滤。
     */
    public static ListTasksQuery ofProject(UUID projectId) {
        return new ListTasksQuery(projectId, null);
    }
}
