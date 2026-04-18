package com.loree.knowledge.application.command;

import com.loree.shared.cqrs.Command;

import java.util.UUID;

/**
 * 软删除一条 Knowledge 关联。
 *
 * <p>REMOVED 是终态：同一条 Link 二次删除抛
 * {@link com.loree.knowledge.domain.link.KnowledgeLinkAlreadyRemovedException}。
 * 如需恢复，用户须走"再次创建"，会得到一个新的 LinkId。
 */
public record RemoveKnowledgeLinkCommand(UUID linkId) implements Command {

    public RemoveKnowledgeLinkCommand {
        if (linkId == null) {
            throw new IllegalArgumentException("linkId 不可为 null");
        }
    }
}
