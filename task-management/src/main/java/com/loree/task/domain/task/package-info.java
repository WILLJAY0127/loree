/**
 * Task 聚合（含值对象、事件、异常）及其领域模型定义。
 *
 * <h3>对其他模块的可见性</h3>
 * 本包通过 {@link org.springframework.modulith.NamedInterface @NamedInterface("task-events")}
 * 对外开放，允许 M2（KnowledgeNetwork）以"Conformist"方式订阅本包下的
 * {@link com.loree.task.domain.task.TaskEvent} 并在 ACL 层转换。
 *
 * <p>虽然开放会一并暴露 {@link com.loree.task.domain.task.Task} 聚合类型，
 * 但跨 BC 使用约定是<b>只订阅事件、不直接实例化 / 修改聚合</b>。
 * 未来若希望进一步收紧，可将 {@code TaskEvent} 迁入 {@code com.loree.task.api.events}
 * 子包、仅开放子包。
 */
@org.springframework.modulith.NamedInterface("task-events")
package com.loree.task.domain.task;
