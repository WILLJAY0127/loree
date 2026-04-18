/**
 * Knowledge 聚合领域模型（事件 / 值对象 / 异常）。
 *
 * <p>通过 {@link org.springframework.modulith.NamedInterface @NamedInterface("knowledge-events")}
 * 向 M3（ReviewScheduling）开放，供其订阅 {@link com.loree.knowledge.domain.knowledge.KnowledgeEvent}
 * 生命周期事件（与 M1 的 {@code task-events} 对称）。
 */
@org.springframework.modulith.NamedInterface("knowledge-events")
package com.loree.knowledge.domain.knowledge;
