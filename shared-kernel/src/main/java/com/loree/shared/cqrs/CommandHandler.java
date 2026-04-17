package com.loree.shared.cqrs;

/**
 * 命令处理器接口。
 *
 * <p>每个 {@link Command} 对应唯一一个 {@code CommandHandler}。处理器的职责：
 * <ol>
 *   <li>加载聚合（从 EventStore 重建）</li>
 *   <li>调用聚合方法执行业务规则</li>
 *   <li>将聚合产生的新事件写入 EventStore（带乐观锁）</li>
 *   <li>通过 Spring ApplicationEventPublisher 发布领域事件</li>
 * </ol>
 *
 * @param <C> 命令类型
 */
public interface CommandHandler<C extends Command> {

    /**
     * 处理命令。无返回值 —— 结果由后续事件驱动（客户端通过查询读取新状态）。
     * 如需返回聚合 ID 等少量信息，可扩展为 {@code CommandHandler<C, R>}。
     */
    void handle(C command);
}
