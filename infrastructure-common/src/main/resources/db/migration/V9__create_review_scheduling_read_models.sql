-- ============================================================================
-- V9 —— ReviewScheduling 读模型（Phase 4 / M3）
--
-- 今日复习列表不设独立表：由 Query 时按 next_review_date + 优先级动态计算，
-- 与 PRD「顺延」语义一致（超出 10 条的自然留在后续日期）。
-- ============================================================================

CREATE TABLE review_schedule_view (
    knowledge_id          UUID            NOT NULL,
    status                VARCHAR(20)     NOT NULL,
    schedule_priority       VARCHAR(10)     NOT NULL,
    next_review_date        DATE            NOT NULL,
    deposited_at            TIMESTAMPTZ     NOT NULL,
    tier_round              INT             NOT NULL DEFAULT 0,
    total_completions       INT             NOT NULL DEFAULT 0,
    consecutive_mastered    INT             NOT NULL DEFAULT 0,
    last_completed_at       TIMESTAMPTZ,
    updated_at              TIMESTAMPTZ     NOT NULL,

    CONSTRAINT pk_review_schedule_view PRIMARY KEY (knowledge_id),
    CONSTRAINT chk_review_schedule_status
        CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    CONSTRAINT chk_review_schedule_priority
        CHECK (schedule_priority IN ('P1', 'P2', 'P3'))
);

COMMENT ON TABLE  review_schedule_view                    IS 'M3 读模型 — 每知识点一条复习排期';
COMMENT ON COLUMN review_schedule_view.knowledge_id     IS '与 ReviewSchedule 聚合根 ID 同值，亦等于 KnowledgeId';
COMMENT ON COLUMN review_schedule_view.tier_round       IS '当前优先级档位下的间隔阶段：0=尚未完成首轮；每完成一次「会」递增，模糊/不会/降档后归零';
COMMENT ON COLUMN review_schedule_view.next_review_date IS '下次应复习的日历日（UTC 日期），与 PRD 间隔表对齐';

CREATE INDEX idx_review_schedule_next_date
    ON review_schedule_view (next_review_date)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_review_schedule_active_priority
    ON review_schedule_view (status, schedule_priority, next_review_date);


CREATE TABLE review_history_view (
    record_id               UUID            NOT NULL,
    knowledge_id          UUID            NOT NULL,
    completed_at          TIMESTAMPTZ     NOT NULL,
    scheduled_date        DATE            NOT NULL,
    mastery               VARCHAR(10)     NOT NULL,
    note                  TEXT,
    schedule_priority_after VARCHAR(10)   NOT NULL,
    next_review_date_after DATE           NOT NULL,
    tier_round_after      INT             NOT NULL,
    total_completions_after INT           NOT NULL,

    CONSTRAINT pk_review_history_view PRIMARY KEY (record_id),
    CONSTRAINT chk_review_history_mastery
        CHECK (mastery IN ('YES', 'HAZY', 'NO')),
    CONSTRAINT chk_review_history_priority_after
        CHECK (schedule_priority_after IN ('P1', 'P2', 'P3'))
);

COMMENT ON TABLE  review_history_view IS 'M3 读模型 — 每次复习作答一条';

CREATE INDEX idx_review_history_knowledge_time
    ON review_history_view (knowledge_id, completed_at DESC);
