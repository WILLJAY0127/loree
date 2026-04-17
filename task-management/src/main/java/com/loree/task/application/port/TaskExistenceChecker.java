package com.loree.task.application.port;

import java.util.UUID;

/**
 * 判断某项目下是否存在任务的端口。
 *
 * <p>"删除项目前必须无关联任务"是跨聚合约束：Project 聚合不感知 Task 聚合，
 * 这个判定必须在应用层完成。为了让 {@code DeleteProjectCommandHandler} 不直接依赖
 * Task BC 的查询代码（保持 Modulith 模块边界），抽象成此端口。
 *
 * <h3>实现策略</h3>
 * <ul>
 *   <li>M2.1：{@code NoopTaskExistenceChecker} 恒返回 {@code false}，
 *       Task 聚合尚未落地，现实中不可能有任务存在</li>
 *   <li>M2.2：替换为查询 {@code task_board_view} 的实现</li>
 * </ul>
 */
public interface TaskExistenceChecker {

    /**
     * 指定项目下是否存在（未删除的）任务。
     */
    boolean hasTasksForProject(UUID projectId);
}
