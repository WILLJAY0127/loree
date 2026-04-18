package com.loree.task.domain.task;

import com.loree.shared.domain.DomainEvent;
import com.loree.shared.domain.EventType;
import com.loree.task.domain.project.ProjectId;

import java.time.Instant;
import java.util.UUID;

/**
 * Task 聚合的所有领域事件。
 *
 * <h3>本 Commit 覆盖范围（生命周期事件 7 个）</h3>
 * <ol>
 *   <li>{@link Created}                —— 任务创建</li>
 *   <li>{@link Started}                —— TODO → IN_PROGRESS</li>
 *   <li>{@link SubmittedForReview}     —— IN_PROGRESS → PENDING_REVIEW</li>
 *   <li>{@link Approved}               —— PENDING_REVIEW → PASSED_PENDING_KNOWLEDGE</li>
 *   <li>{@link Rejected}               —— PENDING_REVIEW → REJECTED（附 {@link RejectReason}）</li>
 *   <li>{@link Restarted}              —— REJECTED → IN_PROGRESS</li>
 *   <li>{@link Completed}              —— PASSED_PENDING_KNOWLEDGE → DONE（M3 由 Deposit 监听器触发）</li>
 * </ol>
 *
 * <h3>编辑类细粒度事件</h3>
 * 标题 / 时长 / 验收标准 / 子模块 / 截止时间变更事件将在后续 commit（M2.2 Commit 5）中引入，
 * 采用"一字段一事件"模型（与 {@code ProjectEvent} 保持一致）。
 *
 * <h3>注册表名约束</h3>
 * 每个事件 {@link EventType#value()} 在整个系统内必须唯一，反序列化依赖此名而非 Java 全限定类名。
 */
public sealed interface TaskEvent extends DomainEvent {

    TaskId taskId();

    @EventType("TaskCreated")
    record Created(
            UUID eventId,
            TaskId taskId,
            ProjectId projectId,
            TaskTitle title,
            EstimatedDuration duration,
            AcceptanceCriteria criteria,
            String subModule,   // 可为 null（未标注子模块）
            Instant dueAt,      // 可为 null（未设置截止时间）
            Instant occurredAt
    ) implements TaskEvent {

        public static Created now(TaskId taskId,
                                  ProjectId projectId,
                                  TaskTitle title,
                                  EstimatedDuration duration,
                                  AcceptanceCriteria criteria,
                                  String subModule,
                                  Instant dueAt) {
            return new Created(UUID.randomUUID(), taskId, projectId, title, duration, criteria,
                    subModule, dueAt, Instant.now());
        }
    }

    @EventType("TaskStarted")
    record Started(
            UUID eventId,
            TaskId taskId,
            Instant occurredAt
    ) implements TaskEvent {

        public static Started now(TaskId taskId) {
            return new Started(UUID.randomUUID(), taskId, Instant.now());
        }
    }

    @EventType("TaskSubmittedForReview")
    record SubmittedForReview(
            UUID eventId,
            TaskId taskId,
            Instant occurredAt
    ) implements TaskEvent {

        public static SubmittedForReview now(TaskId taskId) {
            return new SubmittedForReview(UUID.randomUUID(), taskId, Instant.now());
        }
    }

    @EventType("TaskApproved")
    record Approved(
            UUID eventId,
            TaskId taskId,
            Instant occurredAt
    ) implements TaskEvent {

        public static Approved now(TaskId taskId) {
            return new Approved(UUID.randomUUID(), taskId, Instant.now());
        }
    }

    @EventType("TaskRejected")
    record Rejected(
            UUID eventId,
            TaskId taskId,
            RejectReason reason,
            Instant occurredAt
    ) implements TaskEvent {

        public static Rejected now(TaskId taskId, RejectReason reason) {
            return new Rejected(UUID.randomUUID(), taskId, reason, Instant.now());
        }
    }

    @EventType("TaskRestarted")
    record Restarted(
            UUID eventId,
            TaskId taskId,
            Instant occurredAt
    ) implements TaskEvent {

        public static Restarted now(TaskId taskId) {
            return new Restarted(UUID.randomUUID(), taskId, Instant.now());
        }
    }

    @EventType("TaskCompleted")
    record Completed(
            UUID eventId,
            TaskId taskId,
            Instant occurredAt
    ) implements TaskEvent {

        public static Completed now(TaskId taskId) {
            return new Completed(UUID.randomUUID(), taskId, Instant.now());
        }
    }
}
