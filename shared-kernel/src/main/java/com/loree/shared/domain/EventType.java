package com.loree.shared.domain;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标注领域事件类的「注册表名」。
 *
 * <p>Event Store 的 {@code event_type} 列不存 Java 全限定类名（会被重构打断），
 * 而是存这里声明的逻辑名。反序列化时 {@code EventTypeRegistry} 按名查类。
 *
 * <h3>命名规范</h3>
 * <ul>
 *   <li>格式：{@code <Aggregate><Action>}，首字母大写驼峰，例如 {@code ProjectCreated}、{@code TaskApproved}</li>
 *   <li>事件 schema 破坏性演进时，加版本后缀：{@code TaskApprovedV2}</li>
 *   <li>同一项目内名称必须全局唯一</li>
 * </ul>
 *
 * <h3>示例</h3>
 * <pre>{@code
 * public sealed interface TaskEvent extends DomainEvent {
 *     @EventType("TaskCreated")
 *     record Created(UUID taskId, ProjectId projectId, ..., Instant occurredAt) implements TaskEvent {}
 *
 *     @EventType("TaskApproved")
 *     record Approved(UUID taskId, Instant occurredAt) implements TaskEvent {}
 * }
 * }</pre>
 *
 * <p><b>为什么不存类名？</b>一旦把 {@code com.loree.task.domain.event.TaskEvent$Approved}
 * 重构到别的包，所有历史事件立刻变成反序列化不了的砖头。用逻辑名则可安心重构。
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
public @interface EventType {

    /**
     * 事件的注册表名，需保证在整个系统内唯一。
     */
    String value();
}
