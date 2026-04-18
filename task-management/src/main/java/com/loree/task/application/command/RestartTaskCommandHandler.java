package com.loree.task.application.command;

import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.task.Task;
import org.springframework.stereotype.Component;

/**
 * {@link RestartTaskCommand} 处理器：REJECTED → IN_PROGRESS。
 */
@Component
public class RestartTaskCommandHandler extends AbstractTaskModifyCommandHandler<RestartTaskCommand> {

    public RestartTaskCommandHandler(EventStore eventStore) {
        super(eventStore);
    }

    @Override
    protected void executeCommand(Task task, RestartTaskCommand command) {
        task.restart();
    }
}
