package com.loree.task.application.command;

import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.task.RejectReason;
import com.loree.task.domain.task.Task;
import org.springframework.stereotype.Component;

/**
 * {@link RejectTaskCommand} 处理器：PENDING_REVIEW → REJECTED。
 *
 * <p>原始字符串 {@code reason} 在此处包装为 {@link RejectReason} 值对象，由其构造
 * 校验器执行"非空 / 长度 ≤ 500"约束；失败抛 {@code IllegalArgumentException}。
 */
@Component
public class RejectTaskCommandHandler extends AbstractTaskModifyCommandHandler<RejectTaskCommand> {

    public RejectTaskCommandHandler(EventStore eventStore) {
        super(eventStore);
    }

    @Override
    protected void executeCommand(Task task, RejectTaskCommand command) {
        task.reject(RejectReason.of(command.reason()));
    }
}
