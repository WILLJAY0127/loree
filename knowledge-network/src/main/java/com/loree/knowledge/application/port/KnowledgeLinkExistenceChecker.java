package com.loree.knowledge.application.port;

import java.util.UUID;

/**
 * 知识关联唯一性校验端口（Hexagonal Port，Phase 3 / M2 块 D2）。
 *
 * <h3>为什么命令层需要跨聚合读</h3>
 * "同一对端点 (A, B) 只能有一条活跃 Link" 是一条<b>跨聚合</b>的不变量：
 * 单个 {@code KnowledgeLink} 聚合只知道自己的 fromId / toId，无法保证
 * 全局唯一。Event Sourcing 下若不在写入前判重，多次 create 会产生多个
 * 独立的 LinkId，造成投影侧 {@code stats.link_count} 累加失真、
 * {@code knowledge_detail_view.linked_ids} 数组重复等问题。
 *
 * <p>因此命令层在 append 前查询读模型 {@code knowledge_link_view} 做唯一性
 * 预检查 —— 属于 DDD 中允许的"集合级唯一性（set-based invariant）"
 * 跨聚合查询模式。
 *
 * <h3>语义</h3>
 * <ul>
 *   <li>"活跃" = 当前 {@code knowledge_link_view} 中存在该端点对对应行；
 *       一旦 {@link com.loree.knowledge.application.command.RemoveKnowledgeLinkCommand}
 *       执行完毕，投影会 DELETE 此行，后续判重视为"不存在"，可重新建立</li>
 *   <li>无向判断：无需调用方预先排序，适配器内部会按 UUID 自然序规范化</li>
 * </ul>
 *
 * <h3>为什么是 Port 而非直接注入 Repository</h3>
 * 命令层不应直接依赖基础设施层的 JDBC Repository 类型；通过端口声明
 * 意图（"我只需要判断是否存在"），便于将来替换为缓存 / 其他后端。
 */
public interface KnowledgeLinkExistenceChecker {

    /**
     * 判断两个知识点之间是否已存在活跃关联。
     *
     * @param a 一端（任意顺序）
     * @param b 另一端
     * @return {@code true} 当读模型 {@code knowledge_link_view} 中存在
     *         对应端点对的活跃记录
     */
    boolean activeLinkExists(UUID a, UUID b);
}
