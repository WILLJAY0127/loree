-- ============================================================================
-- V3 —— 聚合快照表（一期预留，暂不启用）
--
-- 设计目的：当某个聚合的事件流过长（例如 > 500 个事件）导致重建耗时显著时，
-- 可定期保存快照，重建时仅 replay 快照之后的增量事件。
--
-- 一期（单用户场景）每个聚合事件数 < 30，无需快照即可秒级重建。
-- 预留此表 + SnapshotStore 接口供未来扩展。
-- ============================================================================

CREATE TABLE snapshot_store (
    aggregate_type  VARCHAR(100)    NOT NULL,
    aggregate_id    UUID            NOT NULL,
    version         INT             NOT NULL,
    state           JSONB           NOT NULL,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT pk_snapshot_store PRIMARY KEY (aggregate_type, aggregate_id)
);

COMMENT ON TABLE  snapshot_store                IS '聚合快照表 — 一期预留，暂不启用';
COMMENT ON COLUMN snapshot_store.version        IS '快照对应的聚合版本号；重建时 load_events WHERE version > snapshot.version';
COMMENT ON COLUMN snapshot_store.state          IS '聚合状态的 JSON 序列化';
