package com.loree.task.application.command;

import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.project.Project;
import com.loree.task.domain.project.ProjectPeriod;
import org.springframework.stereotype.Component;

/**
 * {@link ChangeProjectPeriodCommand} 处理器。
 */
@Component
public class ChangeProjectPeriodCommandHandler
        extends AbstractProjectCommandHandler<ChangeProjectPeriodCommand> {

    public ChangeProjectPeriodCommandHandler(EventStore eventStore) {
        super(eventStore);
    }

    @Override
    protected void executeCommand(Project project, ChangeProjectPeriodCommand command) {
        project.changePeriod(ProjectPeriod.ofNullable(command.newPeriod()));
    }
}
