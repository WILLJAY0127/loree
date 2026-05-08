package com.loree.task.application.command;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link UpdateProjectCommand} 处理器：把"一次 PUT 多字段"拆成三次细粒度调用。
 *
 * <h3>顺序与失败语义</h3>
 * 三次调用按 name → goal → period 顺序执行，外层 {@code @Transactional} 保证
 * 整体原子性：任何一次抛异常都会回滚之前已 append 的事件。乐观锁冲突会出现在
 * 第二/第三次调用时（聚合 version 已变化）；当前 EventStore 实现会以
 * {@code expectedVersion = history.size()} 作预检，所以 commit 之前就能感知冲突
 * 并整体回滚。
 *
 * <h3>幂等</h3>
 * 字段值与当前相等时聚合不产生事件，三次调用都可能"零事件"，整体调用零副作用。
 */
@Component
public class UpdateProjectCommandHandler {

    private final RenameProjectCommandHandler renameHandler;
    private final ChangeProjectGoalCommandHandler changeGoalHandler;
    private final ChangeProjectPeriodCommandHandler changePeriodHandler;

    public UpdateProjectCommandHandler(RenameProjectCommandHandler renameHandler,
                                       ChangeProjectGoalCommandHandler changeGoalHandler,
                                       ChangeProjectPeriodCommandHandler changePeriodHandler) {
        this.renameHandler = renameHandler;
        this.changeGoalHandler = changeGoalHandler;
        this.changePeriodHandler = changePeriodHandler;
    }

    @Transactional
    public void handle(UpdateProjectCommand command) {
        if (command.name() != null && !command.name().isBlank()) {
            renameHandler.handle(new RenameProjectCommand(command.projectId(), command.name()));
        }
        if (command.goal() != null) {
            changeGoalHandler.handle(new ChangeProjectGoalCommand(command.projectId(), command.goal()));
        }
        if (command.period() != null) {
            changePeriodHandler.handle(new ChangeProjectPeriodCommand(command.projectId(), command.period()));
        }
    }
}
