package com.loree.task.infrastructure.port;

import com.loree.task.application.port.TaskExistenceChecker;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * {@link TaskExistenceChecker} 的占位实现：总是返回 {@code false}。
 *
 * <p>M2.1 阶段 Task 聚合尚未落地，系统中不可能有任务存在，这个实现与真实世界一致。
 * M2.2 落地 Task 聚合与 {@code task_board_view} 后，将其替换为查询实现，或追加
 * {@code @ConditionalOnMissingBean} 由真实实现覆盖。
 */
@Component
public class NoopTaskExistenceChecker implements TaskExistenceChecker {

    // TODO [M2.2] 替换为查询 task_board_view 的真实实现
    @Override
    public boolean hasTasksForProject(UUID projectId) {
        return false;
    }
}
