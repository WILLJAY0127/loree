-- ============================================================================
-- V1 —— 事件存储核心表（Event Sourcing 基础设施）
-- 
-- 设计要点：
--   * 严格 append-only，业务不得 UPDATE/DELETE
--   * (aggregate_type, aggregate_id, version) 作唯一约束，用于乐观并发控制
--   * payload / metadata 使用 JSONB，支持按属性索引和查询
--   * PostgreSQL 13+ 内置 gen_random_uuid()，无需 pgcrypto 扩展
-- ============================================================================

CREATE TABLE event_store (
    event_id        UUID            NOT NULL DEFAULT gen_random_uuid(),
    aggregate_type  VARCHAR(100)    NOT NULL,
    aggregate_id    UUID            NOT NULL,
    version         INT             NOT NULL,
    event_type      VARCHAR(200)    NOT NULL,
    payload         JSONB           NOT NULL,
    metadata        JSONB           DEFAULT '{}',
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT pk_event_store PRIMARY KEY (event_id),
    CONSTRAINT uq_aggregate_version UNIQUE (aggregate_type, aggregate_id, version)
);

COMMENT ON TABLE  event_store                   IS '事件溯源核心存储表 — append-only，不可修改/删除';
COMMENT ON COLUMN event_store.aggregate_type    IS '聚合类型标识，如 Task, Knowledge, ReviewSchedule, Project, KnowledgeLink';
COMMENT ON COLUMN event_store.aggregate_id      IS '聚合根实例 ID';
COMMENT ON COLUMN event_store.version           IS '聚合版本号，从 1 开始递增，用于乐观并发控制';
COMMENT ON COLUMN event_store.event_type        IS '事件逻辑名，由 @EventType 注解声明，如 TaskApproved / ProjectCreated';
COMMENT ON COLUMN event_store.payload           IS '事件数据 JSON，包含事件的全部业务字段';
COMMENT ON COLUMN event_store.metadata          IS '元数据 JSON，如 {role: "MIND", correlationId: "xxx"}';

-- 主查询路径：按聚合加载事件流（版本顺序）
CREATE INDEX idx_event_store_aggregate
    ON event_store (aggregate_type, aggregate_id, version);

-- 投影器重放路径：按事件类型 + 时间区间拉取
CREATE INDEX idx_event_store_type_time
    ON event_store (event_type, created_at);

-- 全局时间线查询
CREATE INDEX idx_event_store_created_at
    ON event_store (created_at);
