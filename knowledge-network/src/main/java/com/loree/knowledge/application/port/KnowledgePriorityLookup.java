package com.loree.knowledge.application.port;

import java.util.Optional;
import java.util.UUID;

/**
 * 读取知识点当前优先级（读模型），供 M3 在恢复归档等场景同步复习档位。
 */
public interface KnowledgePriorityLookup {

    Optional<String> findKnowledgePriority(UUID knowledgeId);
}
