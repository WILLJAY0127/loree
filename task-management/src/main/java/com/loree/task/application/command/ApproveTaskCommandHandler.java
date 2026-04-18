package com.loree.task.application.command;

import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.task.Task;
import org.springframework.stereotype.Component;

/**
 * {@link ApproveTaskCommand} 处理器：PENDING_REVIEW → PASSED_PENDING_KNOWLEDGE。
 */
@Component
public class ApproveTaskCommandHandler extends AbstractTaskModifyCommandHandler<ApproveTaskCommand> {

    public ApproveTaskCommandHandler(EventStore eventStore) {
        super(eventStore);
    }

    @Override
    protected void executeCommand(Task task, ApproveTaskCommand command) {
        task.approve();
    }
}
