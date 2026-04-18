package com.loree.task.application.listener;

import com.loree.shared.domain.DomainEvent;
import com.loree.shared.eventsourcing.EventStore;
import com.loree.shared.integration.DepositCompletedEvent;
import com.loree.task.domain.task.Task;
import com.loree.task.domain.task.TaskId;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.UUID;

/**
 * M1 TaskManagement 侧的跨 BC 事件监听器（ACL）。
 *
 * <h3>职责</h3>
 * 监听 M2 发布的 {@link DepositCompletedEvent}，在 AFTER_COMMIT 阶段加载对应
 * {@link Task} 聚合并调用 {@link Task#complete()}，把状态从
 * {@code PASSED_PENDING_KNOWLEDGE} 推到 {@code DONE}。
 *
 * <h3>与 {@code TaskApprovedListener} 的对称性</h3>
 * 一条"M1 → M2 → M1"的跨 BC 流水线：
 * <pre>
 *   M1 ApproveTask            → TaskEvent.Approved
 *                             → M2 TaskApprovedListener → deposit_session OPEN
 *   M2 completeDeposit        → DepositCompletedEvent
 *                             → M1 DepositCompletedListener → Task.complete → TaskCompleted
 * </pre>
 * 两条监听器都用 AFTER_COMMIT + REQUIRES_NEW，保证任一节点失败只回滚自身，
 * 原始事件已落盘，可通过 Spring Modulith event_publication 表 / 手工重放恢复。
 *
 * <h3>幂等性</h3>
 * {@code Task.complete} 在非 {@code PASSED_PENDING_KNOWLEDGE} 态会抛
 * {@code IllegalStateTransitionException}。若 M2 重复发 DepositCompletedEvent，
 * 第二次调用时任务已 DONE，异常会让本监听器的新事务回滚，
 * 但原始 M2 事务早已提交，{@code deposit_session.status='COMPLETED'} 保持一致。
 * 当前仅记日志（未引入日志框架），未来可以在异常包裹层过滤"二次完成"为 warn。
 */
@Component
public class DepositCompletedListener {

    private static final String AGGREGATE_TYPE = "Task";

    private final EventStore eventStore;

    public DepositCompletedListener(EventStore eventStore) {
        this.eventStore = eventStore;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(DepositCompletedEvent event) {
        UUID taskId = event.taskId();
        List<DomainEvent> history = eventStore.loadEvents(AGGREGATE_TYPE, taskId);
        if (history.isEmpty()) {
            return;
        }

        Task task = Task.reconstitute(TaskId.of(taskId), history);
        task.complete();

        List<DomainEvent> newEvents = task.getUncommittedEvents();
        if (newEvents.isEmpty()) {
            return;
        }
        eventStore.appendEvents(AGGREGATE_TYPE, taskId, history.size(), newEvents);
        task.markEventsAsCommitted();
    }
}
