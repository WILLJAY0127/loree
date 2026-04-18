-- ============================================================================
-- V7 —— 跨模块公共表（Phase 3 / M2 块 A）
--
-- 本脚本目前仅含 deposit_session：追踪任务验收通过后的"沉淀会话"状态，
-- 连接 M1（TaskManagement）与 M2（KnowledgeNetwork）两个 BC：
--
--   * M1 TaskApproved 事件 → M2 TaskApprovedListener 打开沉淀会话（status=OPEN）
--   * M2 DepositService 提交沉淀（0 ~ N 条）→ 发 DepositCompletedEvent
--   * M1 DepositCompletedListener → Task 聚合 complete() → 状态推至 DONE
--   * M2 投影器把 knowledge_count 写回 deposit_session 以便前端看板展示
--
-- 为什么是"公共表"而非 M1 / M2 内部读模型：
--   deposit_session 的 task_id 来源于 M1，knowledge_count 来源于 M2，
--   两个 BC 都要写 / 都要读，放在任一 BC 的 migration 都违反边界；
--   统一挪到 infrastructure-common 的迁移脚本并与两个 Listener 配对。
-- ============================================================================

CREATE TABLE deposit_session (
    task_id         UUID            NOT NULL,
    status          VARCHAR(20)     NOT NULL DEFAULT 'OPEN',
    knowledge_count INT             NOT NULL DEFAULT 0,
    opened_at       TIMESTAMPTZ     NOT NULL DEFAULT now(),
    completed_at    TIMESTAMPTZ,

    CONSTRAINT pk_deposit_session  PRIMARY KEY (task_id),
    CONSTRAINT chk_deposit_status  CHECK (status IN ('OPEN', 'COMPLETED'))
);

COMMENT ON TABLE  deposit_session                 IS '沉淀会话追踪 — 任务验收通过后开启，沉淀完成（含 0 条确认）后关闭';
COMMENT ON COLUMN deposit_session.task_id         IS 'PK，一个任务最多对应一个沉淀会话；追加沉淀在会话关闭后独立走 knowledge/append 路径';
COMMENT ON COLUMN deposit_session.status          IS 'OPEN（等待精神沉淀）/ COMPLETED（沉淀已提交，不论 0 条还是 N 条）';
COMMENT ON COLUMN deposit_session.knowledge_count IS '本会话已沉淀的知识点数；0 条 + status=COMPLETED 表示精神确认"本次无新知识"';
