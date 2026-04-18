-- ============================================================================
-- V6 —— KnowledgeNetwork 读模型（Phase 3 / M2 块 A）
--
-- 设计要点：
--   * 5 张表都是 Knowledge / KnowledgeLink 聚合事件的 CQRS 读侧投影，
--     由事件流（KnowledgeDeposited / KnowledgeContentUpdated /
--     KnowledgeTagsUpdated / KnowledgePriorityChanged / KnowledgeArchived /
--     KnowledgeRestored / KnowledgeLinkCreated / KnowledgeLinkRemoved）
--     异步更新，不由业务代码直接 INSERT
--   * project_name / from_content / to_content / from_tags / to_tags 冗余存储，
--     避免列表 / 详情页 JOIN；对应上游事件（项目重命名、知识点编辑、标签调整）
--     会刷新所有冗余副本
--   * priority / status 列存字符串（不用 PG enum），便于 Flyway 无痛扩展；
--     取值范围由应用层 Priority VO 约束（P1 / P2 / P3）
--   * tags / linked_ids / review_notes 用 JSONB，搜索能力 + 索引支持 > TEXT[]
--   * knowledge_network_stats 单行表：主键 + chk_singleton 保证只存在 id=1 一行；
--     迁移末尾插入初始行，避免 Projector UPDATE 0 行的 "需要先 INSERT" 检查
--   * from_id < to_id 的规范化由聚合层保证，DB 层不加 CHECK，留出未来重构空间
--
-- 编号说明：
--   数据库设计文档把本脚本标号为 V5，但实际落地中 V4 / V5 已分别分配给
--   project_view / task_management 读模型（M1 拆成了 M2.1 + M2.2 两个子阶段），
--   整体往后挪一位 → V6。ReviewScheduling 与 deposit_session 同步后移到 V7 / V8。
-- ============================================================================

-- ------------------------------------------------------------------ list

CREATE TABLE knowledge_list_view (
    knowledge_id    UUID            NOT NULL,
    task_id         UUID,
    project_id      UUID            NOT NULL,
    project_name    VARCHAR(200)    NOT NULL,
    content         TEXT            NOT NULL,
    tags            JSONB           NOT NULL DEFAULT '[]',
    priority        VARCHAR(10)     NOT NULL,
    link_count      INT             NOT NULL DEFAULT 0,
    is_archived     BOOLEAN         NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ     NOT NULL,
    updated_at      TIMESTAMPTZ     NOT NULL,
    archived_at     TIMESTAMPTZ,

    CONSTRAINT pk_knowledge_list_view PRIMARY KEY (knowledge_id)
);

COMMENT ON TABLE  knowledge_list_view           IS 'M2 读模型 — 知识点管理列表';
COMMENT ON COLUMN knowledge_list_view.task_id   IS 'NULL 表示独立创建的知识点（无任务关联）';
COMMENT ON COLUMN knowledge_list_view.tags      IS 'JSON 数组，如 ["递归", "函数式"]；由 Knowledge 聚合 TagSet VO 投影而来';
COMMENT ON COLUMN knowledge_list_view.priority  IS 'P1 / P2 / P3，由应用层 Priority VO 约束';
COMMENT ON COLUMN knowledge_list_view.link_count IS '当前活跃关联数；KnowledgeLinkCreated/Removed 事件 +1/-1';

CREATE INDEX idx_knowledge_list_project  ON knowledge_list_view (project_id);
CREATE INDEX idx_knowledge_list_priority ON knowledge_list_view (priority);
CREATE INDEX idx_knowledge_list_archived ON knowledge_list_view (is_archived);
CREATE INDEX idx_knowledge_list_tags     ON knowledge_list_view USING GIN (tags);

-- ------------------------------------------------------------------ detail

CREATE TABLE knowledge_detail_view (
    knowledge_id    UUID            NOT NULL,
    task_id         UUID,
    project_id      UUID            NOT NULL,
    project_name    VARCHAR(200)    NOT NULL,
    content         TEXT            NOT NULL,
    tags            JSONB           NOT NULL DEFAULT '[]',
    priority        VARCHAR(10)     NOT NULL,
    is_archived     BOOLEAN         NOT NULL DEFAULT FALSE,
    linked_ids      JSONB           NOT NULL DEFAULT '[]',
    review_notes    JSONB           NOT NULL DEFAULT '[]',
    created_at      TIMESTAMPTZ     NOT NULL,
    updated_at      TIMESTAMPTZ     NOT NULL,
    archived_at     TIMESTAMPTZ,

    CONSTRAINT pk_knowledge_detail_view PRIMARY KEY (knowledge_id)
);

COMMENT ON TABLE  knowledge_detail_view              IS 'M2 读模型 — 知识点详情页';
COMMENT ON COLUMN knowledge_detail_view.linked_ids   IS '关联的知识点 ID 列表 JSON，详情页展示"关联的知识点"区块';
COMMENT ON COLUMN knowledge_detail_view.review_notes IS '复习笔记历史 JSON（M3 ReviewScheduling 回写），示例 [{"date":"2026-04-14","mastery":"会","note":"..."}]';

-- ------------------------------------------------------------------ link

CREATE TABLE knowledge_link_view (
    link_id         UUID            NOT NULL,
    from_id         UUID            NOT NULL,
    to_id           UUID            NOT NULL,
    from_content    VARCHAR(200)    NOT NULL,
    to_content      VARCHAR(200)    NOT NULL,
    from_tags       JSONB           NOT NULL DEFAULT '[]',
    to_tags         JSONB           NOT NULL DEFAULT '[]',
    created_at      TIMESTAMPTZ     NOT NULL,

    CONSTRAINT pk_knowledge_link_view PRIMARY KEY (link_id)
);

COMMENT ON TABLE  knowledge_link_view              IS 'M2 读模型 — 知识关联列表；无向边，聚合层保证 from_id < to_id 规范化存储';
COMMENT ON COLUMN knowledge_link_view.from_content IS '起点知识点内容摘要（截取前 200 字符），展示用';
COMMENT ON COLUMN knowledge_link_view.to_content   IS '终点知识点内容摘要（截取前 200 字符），展示用';

CREATE INDEX idx_knowledge_link_from ON knowledge_link_view (from_id);
CREATE INDEX idx_knowledge_link_to   ON knowledge_link_view (to_id);

-- ------------------------------------------------------------------ stats（单行表）

CREATE TABLE knowledge_network_stats (
    id                      INT             NOT NULL DEFAULT 1,
    active_count            INT             NOT NULL DEFAULT 0,
    archived_count          INT             NOT NULL DEFAULT 0,
    link_count              INT             NOT NULL DEFAULT 0,
    orphan_count            INT             NOT NULL DEFAULT 0,
    week_new_count          INT             NOT NULL DEFAULT 0,
    week_new_link_count     INT             NOT NULL DEFAULT 0,
    last_inspection_at      TIMESTAMPTZ,
    updated_at              TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT pk_knowledge_network_stats PRIMARY KEY (id),
    CONSTRAINT chk_stats_singleton        CHECK (id = 1)
);

COMMENT ON TABLE  knowledge_network_stats                IS 'M2 读模型 — 知识网络健康摘要（单行表，id = 1）';
COMMENT ON COLUMN knowledge_network_stats.orphan_count   IS '孤岛知识点数：无标签（tags=[]，当前约束禁止）或无任何活跃关联的活跃知识点';
COMMENT ON COLUMN knowledge_network_stats.week_new_count IS '本周新增知识点数（自周一 00:00:00 起）';

-- 初始单行：避免 Projector UPDATE 0 行的 "需要先 INSERT" 检查
INSERT INTO knowledge_network_stats (id) VALUES (1);

-- ------------------------------------------------------------------ tag

CREATE TABLE tag_view (
    tag_name        VARCHAR(100)    NOT NULL,
    usage_count     INT             NOT NULL DEFAULT 0,
    last_used_at    TIMESTAMPTZ     NOT NULL,

    CONSTRAINT pk_tag_view PRIMARY KEY (tag_name)
);

COMMENT ON TABLE  tag_view              IS 'M2 读模型 — 全局标签列表（去重 + 使用频次）；用于创建 / 编辑表单的标签推荐下拉';
COMMENT ON COLUMN tag_view.usage_count  IS '当前被多少个活跃知识点引用；归档不递减';
