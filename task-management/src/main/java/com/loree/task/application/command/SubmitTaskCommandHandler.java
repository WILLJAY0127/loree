package com.loree.task.application.command;

import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.task.Task;
import org.springframework.stereotype.Component;

/**
 * {@link SubmitTaskCommand} 处理器：IN_PROGRESS → PENDING_REVIEW。
 */
@Component
public class SubmitTaskCommandHandler extends AbstractTaskModifyCommandHandler<SubmitTaskCommand> {

    public SubmitTaskCommandHandler(EventStore eventStore) {
        super(eventStore);
    }

    @Override
    protected void executeCommand(Task task, SubmitTaskCommand command) {
        task.submit();
    }
}
