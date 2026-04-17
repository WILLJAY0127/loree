package com.loree.task.application.query;

import com.loree.shared.cqrs.Query;

import java.util.List;

/**
 * 列出当前用户的所有活跃项目。
 *
 * <p>M2.1 阶段无筛选参数 —— 单用户系统且上限 5 个项目，全部返回即可。
 * 结果按 {@code updated_at DESC} 排序，与前端"最近活跃的项目优先"习惯一致。
 *
 * <p>未来若需分页 / 过滤，在此 record 上加字段即可，Handler 契约保持不变。
 */
public record ListProjectsQuery() implements Query<List<ProjectView>> {

    public static final ListProjectsQuery INSTANCE = new ListProjectsQuery();
}
