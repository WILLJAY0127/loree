package com.loree.knowledge.application.command;

import com.loree.shared.cqrs.Command;

import java.util.UUID;

/**
 * 创建两个知识点之间的关联（无向）。
 *
 * <h3>职责边界</h3>
 * <ul>
 *   <li>命令只记录"发起方意图"：请求在 {@code fromId}、{@code toId} 之间建立关联</li>
 *   <li>顺序无关：聚合内部会按 UUID 自然序规范化为 {@code from &lt; to}，
 *       调用方无需预排序</li>
 *   <li>LinkId 由 Handler 内部生成，不由调用方传入 —— Link 的身份属于系统</li>
 * </ul>
 *
 * <h3>非幂等</h3>
 * 同一对 (A, B) 多次调用会产生多条独立的 Link 聚合；重复插入防护由 Block C 的
 * {@code knowledge_link_view} 唯一约束提供（未归档的 Link 对同一端点对唯一）。
 *
 * @param fromId 关联一端（允许大于 toId，聚合会规范化）
 * @param toId   关联另一端
 */
public record CreateKnowledgeLinkCommand(UUID fromId, UUID toId) implements Command {

    public CreateKnowledgeLinkCommand {
        if (fromId == null) {
            throw new IllegalArgumentException("fromId 不可为 null");
        }
        if (toId == null) {
            throw new IllegalArgumentException("toId 不可为 null");
        }
    }
}
