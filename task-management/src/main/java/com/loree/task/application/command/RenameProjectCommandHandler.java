package com.loree.task.application.command;

import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.project.Project;
import com.loree.task.domain.project.ProjectName;
import org.springframework.stereotype.Component;

/**
 * {@link RenameProjectCommand} 处理器。
 *
 * <p>新名称与当前名称相同时聚合不产生事件，基类据此跳过 {@code appendEvents}，
 * 因此幂等调用零副作用（无事件、无投影更新、无版本号跳变）。
 */
@Component
public class RenameProjectCommandHandler
        extends AbstractProjectCommandHandler<RenameProjectCommand> {

    public RenameProjectCommandHandler(EventStore eventStore) {
        super(eventStore);
    }

    @Override
    protected void executeCommand(Project project, RenameProjectCommand command) {
        project.rename(ProjectName.of(command.newName()));
    }
}
