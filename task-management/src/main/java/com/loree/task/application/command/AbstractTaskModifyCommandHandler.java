package com.loree.task.application.command;

import com.loree.shared.domain.DomainEvent;
import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.task.Task;
import com.loree.task.domain.task.TaskId;
import com.loree.task.domain.task.TaskNotFoundException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * 五个任务生命周期命令处理器（Start / Submit / Approve / Reject / Restart）
 * 以及 M3 可能新增的 Complete 的通用模板。
 *
 * <h3>统一流程</h3>
 * <ol>
 *   <li>{@link EventStore#loadEvents} 读取聚合历史事件</li>
 *   <li>若无任何事件 → 抛 {@link TaskNotFoundException}</li>
 *   <li>{@link Task#reconstitute} 重建聚合当前状态</li>
 *   <li>{@link #executeCommand} 调用聚合命令方法；状态机由聚合自身保证，
 *       不合法的转移会抛 {@code IllegalStateTransitionException}</li>
 *   <li>若聚合产生了新事件，以 {@code expectedVersion = history.size()} 追加，
 *       触发乐观锁校验 + AFTER_COMMIT 投影；否则静默返回（等同幂等）</li>
 * </ol>
 *
 * <h3>事务语义</h3>
 * {@code handle} 非 final，方便 Spring CGLIB 代理织入 {@link Transactional}；
 * 子类无需自行叠加 @Transactional，继承即可。
 *
 * @param <C> 具体任务命令类型
 */
public abstract class AbstractTaskModifyCommandHandler<C extends TaskCommand> {

    protected static final String AGGREGATE_TYPE = "Task";

    protected final EventStore eventStore;

    protected AbstractTaskModifyCommandHandler(EventStore eventStore) {
        this.eventStore = eventStore;
    }

    @Transactional
    public void handle(C command) {
        UUID aggregateId = command.taskId();
        List<DomainEvent> history = eventStore.loadEvents(AGGREGATE_TYPE, aggregateId);
        if (history.isEmpty()) {
            throw new TaskNotFoundException(aggregateId);
        }

        Task task = Task.reconstitute(TaskId.of(aggregateId), history);
        executeCommand(task, command);

        List<DomainEvent> newEvents = task.getUncommittedEvents();
        if (newEvents.isEmpty()) {
            return;
        }
        eventStore.appendEvents(AGGREGATE_TYPE, aggregateId, history.size(), newEvents);
        task.markEventsAsCommitted();
    }

    /**
     * 子类实现的业务入口：调用聚合对应的命令方法。
     */
    protected abstract void executeCommand(Task task, C command);
}
