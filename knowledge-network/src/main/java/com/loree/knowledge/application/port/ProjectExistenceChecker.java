package com.loree.knowledge.application.port;

import java.util.UUID;

/**
 * 项目存在性校验端口（Hexagonal Port）。
 *
 * <h3>为什么需要</h3>
 * CreateKnowledgeCommand 的 {@code projectId} 必须指向活跃项目，否则会产生
 * "无主知识点"且投影时 project_name JOIN 失败。项目信息归属 M1 TaskManagement BC，
 * 本端口抽象了"是否存在"的只读查询，具体实现由 infrastructure 层装配：
 *
 * <ul>
 *   <li>生产环境：{@code JdbcProjectExistenceChecker} 查 {@code project_view} 共享读模型</li>
 *   <li>单元测试：通过 {@code @MockBean} 或假实现覆盖</li>
 * </ul>
 *
 * <p>项目读模型表 {@code project_view} 由 M1 Flyway V4 建、M1 投影器维护，
 * 但读侧是全局共享的查询存储（M1 M2 都可查）；这与 M2.1 {@code TaskExistenceChecker}
 * 查 {@code task_board_view} 是对称的务实方案，避免引入 BC 同步 RPC。
 */
public interface ProjectExistenceChecker {

    /**
     * @return {@code true} 当给定项目 ID 在当前 {@code project_view} 中存在（即未被删除）
     */
    boolean exists(UUID projectId);
}
