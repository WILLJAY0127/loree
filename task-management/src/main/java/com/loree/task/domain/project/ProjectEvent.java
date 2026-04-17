package com.loree.task.domain.project;

import com.loree.shared.domain.DomainEvent;
import com.loree.shared.domain.EventType;

import java.time.Instant;
import java.util.UUID;

/**
 * Project 聚合的所有领域事件。
 *
 * <h3>事件粒度策略</h3>
 * 采用"一字段一事件"细粒度模型（{@link Renamed} / {@link GoalChanged} / {@link PeriodChanged}），
 * 而非笼统的 {@code ProjectUpdated(changedFields: Map)}。好处：
 * <ul>
 *   <li>事件语义清晰，Event Store 回放/审计一目了然</li>
 *   <li>未来按字段订阅（例如"名称变更通知"）无需额外解析</li>
 *   <li>后期 Schema 演进只影响单个事件类型</li>
 * </ul>
 *
 * <h3>注册表名约束</h3>
 * 每个事件 {@link EventType#value()} 在整个系统内必须唯一，反序列化依赖此名而非 Java 全限定类名。
 */
public sealed interface ProjectEvent extends DomainEvent {

    ProjectId projectId();

    @EventType("ProjectCreated")
    record Created(
            UUID eventId,
            ProjectId projectId,
            ProjectName name,
            ProjectGoal goal,       // 可为 null（未设置目标）
            ProjectPeriod period,   // 可为 null（未设置周期）
            Instant occurredAt
    ) implements ProjectEvent {

        public static Created now(ProjectId projectId,
                                  ProjectName name,
                                  ProjectGoal goal,
                                  ProjectPeriod period) {
            return new Created(UUID.randomUUID(), projectId, name, goal, period, Instant.now());
        }
    }

    @EventType("ProjectRenamed")
    record Renamed(
            UUID eventId,
            ProjectId projectId,
            ProjectName newName,
            Instant occurredAt
    ) implements ProjectEvent {

        public static Renamed now(ProjectId projectId, ProjectName newName) {
            return new Renamed(UUID.randomUUID(), projectId, newName, Instant.now());
        }
    }

    @EventType("ProjectGoalChanged")
    record GoalChanged(
            UUID eventId,
            ProjectId projectId,
            ProjectGoal newGoal,    // 可为 null（清空目标）
            Instant occurredAt
    ) implements ProjectEvent {

        public static GoalChanged now(ProjectId projectId, ProjectGoal newGoal) {
            return new GoalChanged(UUID.randomUUID(), projectId, newGoal, Instant.now());
        }
    }

    @EventType("ProjectPeriodChanged")
    record PeriodChanged(
            UUID eventId,
            ProjectId projectId,
            ProjectPeriod newPeriod,    // 可为 null（清空周期）
            Instant occurredAt
    ) implements ProjectEvent {

        public static PeriodChanged now(ProjectId projectId, ProjectPeriod newPeriod) {
            return new PeriodChanged(UUID.randomUUID(), projectId, newPeriod, Instant.now());
        }
    }

    @EventType("ProjectDeleted")
    record Deleted(
            UUID eventId,
            ProjectId projectId,
            Instant occurredAt
    ) implements ProjectEvent {

        public static Deleted now(ProjectId projectId) {
            return new Deleted(UUID.randomUUID(), projectId, Instant.now());
        }
    }
}
