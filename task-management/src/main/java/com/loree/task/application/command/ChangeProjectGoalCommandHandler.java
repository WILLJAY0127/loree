package com.loree.task.application.command;

import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.project.Project;
import com.loree.task.domain.project.ProjectGoal;
import org.springframework.stereotype.Component;

/**
 * {@link ChangeProjectGoalCommand} 处理器。
 *
 * <p>{@code ProjectGoal.ofNullable} 把空 / 空白字符串规整为 {@code null}，
 * 聚合接到 null 代表"清空目标"。
 */
@Component
public class ChangeProjectGoalCommandHandler
        extends AbstractProjectCommandHandler<ChangeProjectGoalCommand> {

    public ChangeProjectGoalCommandHandler(EventStore eventStore) {
        super(eventStore);
    }

    @Override
    protected void executeCommand(Project project, ChangeProjectGoalCommand command) {
        project.changeGoal(ProjectGoal.ofNullable(command.newGoal()));
    }
}
