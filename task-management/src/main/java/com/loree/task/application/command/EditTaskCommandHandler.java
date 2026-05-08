package com.loree.task.application.command;

import com.loree.shared.domain.DomainEvent;
import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.task.AcceptanceCriteria;
import com.loree.task.domain.task.DueAtInPastException;
import com.loree.task.domain.task.EstimatedDuration;
import com.loree.task.domain.task.Task;
import com.loree.task.domain.task.TaskId;
import com.loree.task.domain.task.TaskNotEditableException;
import com.loree.task.domain.task.TaskNotFoundException;
import com.loree.task.domain.task.TaskStatus;
import com.loree.task.domain.task.TaskTitle;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * {@link EditTaskCommand} 处理器。
 *
 * <h3>不复用 {@code AbstractTaskModifyCommandHandler} 的原因</h3>
 * 抽象基类在 reconstitute 之后直接调用一个 {@code executeCommand}，假设单一聚合方法；
 * 编辑命令需要按字段分别调用 {@code change*}（多次），且要在调用前做"非 TODO 态拒绝"
 * 的应用层规则校验，不适合套基类模板。流程主体仍与基类一致：load → reconstitute →
 * 状态校验 → 多次 change* → append。
 *
 * <h3>幂等</h3>
 * 与单字段编辑处理器一致：{@code Task.change*} 在新值与当前值相等时不产生事件，
 * {@code newEvents.isEmpty()} 时跳过 {@link EventStore#appendEvents}。
 */
@Component
public class EditTaskCommandHandler {

    private static final String AGGREGATE_TYPE = "Task";

    private final EventStore eventStore;

    public EditTaskCommandHandler(EventStore eventStore) {
        this.eventStore = eventStore;
    }

    @Transactional
    public void handle(EditTaskCommand command) {
        UUID taskId = command.taskId();
        List<DomainEvent> history = eventStore.loadEvents(AGGREGATE_TYPE, taskId);
        if (history.isEmpty()) {
            throw new TaskNotFoundException(taskId);
        }

        Task task = Task.reconstitute(TaskId.of(taskId), history);
        if (task.status() != TaskStatus.TODO) {
            throw new TaskNotEditableException(task.id(), task.status());
        }

        if (command.dueAt() != null && !command.dueAt().isAfter(Instant.now())) {
            throw new DueAtInPastException(command.dueAt());
        }

        if (command.title() != null) {
            task.changeTitle(TaskTitle.of(command.title()));
        }
        if (command.estimatedMinutes() != null) {
            task.changeDuration(EstimatedDuration.of(command.estimatedMinutes()));
        }
        if (command.acceptanceCriteria() != null) {
            task.changeCriteria(AcceptanceCriteria.of(command.acceptanceCriteria()));
        }
        if (command.subModule() != null) {
            task.changeSubModule(command.subModule());
        }
        if (command.dueAt() != null) {
            task.changeDueAt(command.dueAt());
        }

        List<DomainEvent> newEvents = task.getUncommittedEvents();
        if (newEvents.isEmpty()) {
            return;
        }
        eventStore.appendEvents(AGGREGATE_TYPE, taskId, history.size(), newEvents);
        task.markEventsAsCommitted();
    }
}
