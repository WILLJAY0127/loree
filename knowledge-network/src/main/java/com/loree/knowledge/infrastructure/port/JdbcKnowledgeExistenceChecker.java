package com.loree.knowledge.infrastructure.port;

import com.loree.knowledge.application.port.KnowledgeExistenceChecker;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 基于 {@code event_store} 判断 Knowledge 聚合是否存在。
 *
 * <h3>为什么查 event_store 而非 knowledge_list_view</h3>
 * 应用层命令（Block B）先于投影器（Block C）交付；查事件源表是"源头真相"，
 * 不受投影滞后 / 投影缺失影响。单次 {@code EXISTS} 查询 + 复合唯一索引
 * {@code uq_aggregate_version}，性能足够（命中索引首行即可返回）。
 */
@Component
public class JdbcKnowledgeExistenceChecker implements KnowledgeExistenceChecker {

    private static final String SQL_EXISTS = """
            SELECT EXISTS(
                SELECT 1 FROM event_store
                 WHERE aggregate_type = 'Knowledge' AND aggregate_id = ?
            )
            """;

    private final JdbcTemplate jdbc;

    public JdbcKnowledgeExistenceChecker(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean exists(UUID knowledgeId) {
        Boolean result = jdbc.queryForObject(SQL_EXISTS, Boolean.class, knowledgeId);
        return Boolean.TRUE.equals(result);
    }
}
