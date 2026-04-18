package com.loree.task.application.command;

import com.loree.shared.cqrs.Command;

import java.util.UUID;

/**
 * 所有 Task 聚合相关命令的共同约束。
 *
 * <p>{@link AbstractTaskModifyCommandHandler} 依赖 {@link #taskId()} 做 EventStore
 * 加载与乐观锁校验；创建类命令（{@code CreateTaskCommand}）不继承本接口，因其
 * aggregateId 由 Handler 内部生成。
 */
public interface TaskCommand extends Command {

    UUID taskId();
}
