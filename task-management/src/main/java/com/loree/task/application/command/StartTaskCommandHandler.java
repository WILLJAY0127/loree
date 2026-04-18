package com.loree.task.application.command;

import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.task.Task;
import org.springframework.stereotype.Component;

/**
 * {@link StartTaskCommand} 处理器：TODO → IN_PROGRESS。
 */
@Component
public class StartTaskCommandHandler extends AbstractTaskModifyCommandHandler<StartTaskCommand> {

    public StartTaskCommandHandler(EventStore eventStore) {
        super(eventStore);
    }

    @Override
    protected void executeCommand(Task task, StartTaskCommand command) {
        task.start();
    }
}
