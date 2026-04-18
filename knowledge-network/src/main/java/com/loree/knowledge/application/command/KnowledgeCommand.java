package com.loree.knowledge.application.command;

import com.loree.shared.cqrs.Command;

import java.util.UUID;

/**
 * 所有以已存在 {@code KnowledgeId} 为目标的命令的共同约束。
 *
 * <p>{@link AbstractKnowledgeModifyCommandHandler} 依赖 {@link #knowledgeId()} 做
 * EventStore 加载与乐观锁校验；创建类命令（{@code CreateKnowledgeCommand}）
 * 不继承本接口，因其 aggregateId 由 Handler 内部生成。
 */
public interface KnowledgeCommand extends Command {

    UUID knowledgeId();
}
