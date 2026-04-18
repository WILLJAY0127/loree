package com.loree.task.domain.task;

/**
 * 任务状态枚举。
 *
 * <h3>状态机</h3>
 * <pre>
 *   TODO ── start ─▶ IN_PROGRESS ── submit ─▶ PENDING_REVIEW ── approve ─▶ PASSED_PENDING_KNOWLEDGE ── complete ─▶ DONE
 *                        ▲                        │
 *                        │                        │
 *                 restart│                        │reject
 *                        │                        ▼
 *                        └──────────────── REJECTED
 * </pre>
 *
 * <p>{@link #PASSED_PENDING_KNOWLEDGE} 表示"已通过评审但尚未沉淀知识"，是学习系统特有的中间态：
 * 评审通过并不等于任务终结，还要求学习者主动沉淀 ≥1 条知识点（{@code DepositCompleted} 事件）
 * 才会跨入 {@link #DONE}。该流转在 M3 由跨 BC 的领域事件监听器驱动，本聚合只负责暴露 {@link Task#complete()}。
 *
 * <p>数据库 {@code status} 列以枚举 {@link Enum#name()} 形式存储；读模型更新与 API 响应共用此名。
 */
public enum TaskStatus {

    /** 已创建，尚未开始。 */
    TODO,

    /** 已开始，进行中。 */
    IN_PROGRESS,

    /** 已提交评审，等待 approve / reject。 */
    PENDING_REVIEW,

    /** 评审被驳回；可 restart 回到 IN_PROGRESS。 */
    REJECTED,

    /** 评审通过但尚未沉淀知识；等待跨 BC 的 {@code DepositCompleted} 事件触发 complete。 */
    PASSED_PENDING_KNOWLEDGE,

    /** 终态：评审通过 + 知识已沉淀。 */
    DONE
}
