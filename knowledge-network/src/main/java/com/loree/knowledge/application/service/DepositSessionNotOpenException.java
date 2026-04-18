package com.loree.knowledge.application.service;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

/**
 * 对不存在或已关闭的沉淀会话执行"沉淀知识 / 关闭会话"操作时抛出。
 *
 * <p>触发场景：
 * <ul>
 *   <li>taskId 对应的任务尚未走到 {@code PASSED_PENDING_KNOWLEDGE}（未创建 session）</li>
 *   <li>session 已是 {@code COMPLETED}（重复关闭、或试图在关闭后继续深度沉淀）</li>
 * </ul>
 *
 * <p>后续"追加沉淀"走独立命令（非 session 语义），不会触发本异常。
 *
 * <p>Web 层映射 {@code 409 Conflict}，错误码 {@code DEPOSIT_SESSION_NOT_OPEN}。
 */
public final class DepositSessionNotOpenException extends DomainException {

    private final UUID taskId;

    public DepositSessionNotOpenException(UUID taskId) {
        super("任务 %s 的沉淀会话不存在或已关闭".formatted(taskId));
        this.taskId = taskId;
    }

    public UUID taskId() {
        return taskId;
    }
}
