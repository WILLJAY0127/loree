package com.loree.knowledge.domain.knowledge;

/**
 * 优先级变更的来源分类（写进 {@code KnowledgePriorityChanged} 事件）。
 *
 * <p>区分 {@link #MANUAL} / {@link #AUTO} 的首要作用：避免 M3 复习调度的
 * {@code PriorityAutoChanged} 事件回写后再次被 M3 监听形成循环 —— M3
 * 只订阅 {@code source = MANUAL} 的变更事件。
 */
public enum PriorityChangeSource {

    /**
     * 精神手动在详情页调整优先级。
     */
    MANUAL,

    /**
     * M3 复习调度根据掌握度联动规则自动调整，通过 {@code PriorityAutoChanged}
     * 事件回写 M2；M2 内部用 AUTO 记录防止 M3 再次订阅。
     */
    AUTO
}
