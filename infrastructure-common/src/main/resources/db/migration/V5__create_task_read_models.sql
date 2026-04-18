-- ============================================================================
-- V5 —— TaskManagement 读模型（M2.2 Task 部分）
--
-- 设计要点：
--   * task_board_view / task_detail_view 均为 Task 聚合的 CQRS 读侧投影，
--     由事件流（TaskCreated / TaskStarted / TaskSubmittedForReview / TaskApproved
--     / TaskRejected / TaskRestarted / TaskCompleted 以及未来的编辑细粒度事件）
--     异步更新，不由业务代码直接 INSERT
--   * project_name 冗余存储，避免看板 / 详情页每次多表 JOIN；
--     Project 重命名事件同样会刷新这两张表
--   * status 列存字符串（而非 enum 类型），便于 Flyway 无痛扩展；
--     取值范围由应用层 TaskStatus 约束
--   * reject_reason 仅在进入 REJECTED 状态时写入；后续 restart 不清空，
--     保留历史痕迹便于复盘（详情页"最近一次驳回原因"）
--   * is_carried_over 默认 false；M3 顺延定时任务批量更新
--   * knowledge_count 预留给 M2（知识网络）沉淀事件接入后维护
-- ============================================================================

CREATE TABLE task_board_view (
    task_id                 UUID            NOT NULL,
    project_id              UUID            NOT NULL,
    project_name            VARCHAR(200)    NOT NULL,
    title                   VARCHAR(500)    NOT NULL,
    status                  VARCHAR(50)     NOT NULL,
    estimated_minutes       INT             NOT NULL,
    acceptance_criteria     TEXT            NOT NULL,
    reject_reason           TEXT,
    sub_module              VARCHAR(200),
    due_at                  TIMESTAMPTZ,
    is_carried_over         BOOLEAN         NOT NULL DEFAULT FALSE,
    created_at              TIMESTAMPTZ     NOT NULL,
    updated_at              TIMESTAMPTZ     NOT NULL,

    CONSTRAINT pk_task_board_view PRIMARY KEY (task_id)
);

COMMENT ON TABLE  task_board_view                     IS 'M1 读模型 — 任务列表 / 看板';
COMMENT ON COLUMN task_board_view.task_id             IS '任务聚合根 ID，来自 TaskCreated.taskId';
COMMENT ON COLUMN task_board_view.project_id          IS '所属项目 ID';
COMMENT ON COLUMN task_board_view.project_name        IS '项目名冗余，项目改名事件同步刷新';
COMMENT ON COLUMN task_board_view.title               IS '任务标题，最长 500';
COMMENT ON COLUMN task_board_view.status              IS 'TODO | IN_PROGRESS | PENDING_REVIEW | REJECTED | PASSED_PENDING_KNOWLEDGE | DONE';
COMMENT ON COLUMN task_board_view.estimated_minutes   IS '预估时长（分钟），1 ≤ x ≤ 120';
COMMENT ON COLUMN task_board_view.acceptance_criteria IS '验收标准，最长 1000';
COMMENT ON COLUMN task_board_view.reject_reason       IS '最近一次驳回原因（进入 REJECTED 时写入，restart 保留）';
COMMENT ON COLUMN task_board_view.sub_module          IS '子模块标签（可空），最长 200';
COMMENT ON COLUMN task_board_view.due_at              IS '截止时间（可空）';
COMMENT ON COLUMN task_board_view.is_carried_over     IS '是否为顺延任务（未完成 / 被驳回，次日自动标记）';
COMMENT ON COLUMN task_board_view.created_at          IS '任务创建时间，来自 TaskCreated.occurredAt';
COMMENT ON COLUMN task_board_view.updated_at          IS '最近一次变更时间';

CREATE INDEX idx_task_board_status
    ON task_board_view (status);

CREATE INDEX idx_task_board_project
    ON task_board_view (project_id);

CREATE INDEX idx_task_board_carried
    ON task_board_view (is_carried_over)
    WHERE is_carried_over = TRUE;


CREATE TABLE task_detail_view (
    task_id                 UUID            NOT NULL,
    project_id              UUID            NOT NULL,
    project_name            VARCHAR(200)    NOT NULL,
    title                   VARCHAR(500)    NOT NULL,
    status                  VARCHAR(50)     NOT NULL,
    estimated_minutes       INT             NOT NULL,
    acceptance_criteria     TEXT            NOT NULL,
    reject_reason           TEXT,
    sub_module              VARCHAR(200),
    due_at                  TIMESTAMPTZ,
    knowledge_count         INT             NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ     NOT NULL,
    updated_at              TIMESTAMPTZ     NOT NULL,

    CONSTRAINT pk_task_detail_view PRIMARY KEY (task_id)
);

COMMENT ON TABLE  task_detail_view                     IS 'M1 读模型 — 任务详情页';
COMMENT ON COLUMN task_detail_view.task_id             IS '任务聚合根 ID，与 task_board_view.task_id 同值';
COMMENT ON COLUMN task_detail_view.project_id          IS '所属项目 ID';
COMMENT ON COLUMN task_detail_view.project_name        IS '项目名冗余，同 task_board_view';
COMMENT ON COLUMN task_detail_view.title               IS '任务标题';
COMMENT ON COLUMN task_detail_view.status              IS '任务状态，与 task_board_view 同步';
COMMENT ON COLUMN task_detail_view.estimated_minutes   IS '预估时长（分钟）';
COMMENT ON COLUMN task_detail_view.acceptance_criteria IS '验收标准';
COMMENT ON COLUMN task_detail_view.reject_reason       IS '最近一次驳回原因';
COMMENT ON COLUMN task_detail_view.sub_module          IS '子模块标签';
COMMENT ON COLUMN task_detail_view.due_at              IS '截止时间';
COMMENT ON COLUMN task_detail_view.knowledge_count     IS '关联的知识点数量（含追加）；M2 知识网络事件接入后维护';
COMMENT ON COLUMN task_detail_view.created_at          IS '任务创建时间';
COMMENT ON COLUMN task_detail_view.updated_at          IS '最近一次变更时间';
