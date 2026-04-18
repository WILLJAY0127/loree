package com.loree.knowledge.infrastructure.port;

import com.loree.knowledge.application.port.KnowledgeLinkExistenceChecker;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 基于 {@code knowledge_link_view} 读模型判断两个知识点之间是否已存在活跃关联。
 *
 * <h3>规范化与查询</h3>
 * Link 聚合层已保证 {@code from_id < to_id}（UUID 自然序），本适配器调用前
 * 同样先做规范化排序，再直接以 {@code (from_id, to_id)} 等值 EXISTS 查询，
 * 命中索引 {@code idx_knowledge_link_from}（或 {@code _to}）即返回。
 *
 * <h3>为什么不查 event_store</h3>
 * 判"活跃"需要同时确认"Link 聚合存在且未 REMOVED"——在 event_store 侧需要
 * 聚合重建才能判断每条 Link 的终态，成本远高于一次读模型 EXISTS。
 * {@code knowledge_link_view} 由 Block C2 投影器维护：Created 插行、
 * Removed 删行，自然就是"活跃集合"的真相。
 *
 * <h3>投影一致性</h3>
 * AFTER_COMMIT 阶段投影器是同步执行（Phase 3 块 C 约定），因此命令层在接到
 * 用户请求时读到的 {@code knowledge_link_view} 状态，与最近一次提交完毕的
 * event_store 状态一致，足够满足本判重场景。
 */
@Component
public class JdbcKnowledgeLinkExistenceChecker implements KnowledgeLinkExistenceChecker {

    private static final String SQL_EXISTS_ACTIVE_LINK = """
            SELECT EXISTS(
                SELECT 1 FROM knowledge_link_view
                 WHERE from_id = ? AND to_id = ?
            )
            """;

    private final JdbcTemplate jdbc;

    public JdbcKnowledgeLinkExistenceChecker(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean activeLinkExists(UUID a, UUID b) {
        UUID from = a;
        UUID to = b;
        if (a.compareTo(b) > 0) {
            from = b;
            to = a;
        }
        Boolean result = jdbc.queryForObject(SQL_EXISTS_ACTIVE_LINK, Boolean.class, from, to);
        return Boolean.TRUE.equals(result);
    }
}
