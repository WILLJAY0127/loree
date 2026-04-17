-- ============================================================================
-- V4 —— TaskManagement 读模型（M2.1 Project 部分）
--
-- 设计要点：
--   * project_view 是 Project 聚合的 CQRS 读侧投影，由事件流（ProjectCreated /
--     ProjectRenamed / ProjectGoalChanged / ProjectPeriodChanged / ProjectDeleted）
--     异步更新，不由业务代码直接 INSERT
--   * 投影器在消费 ProjectDeleted 时 DELETE 行；查询侧只看得到"活"的项目
--   * 命令层的"项目总数 ≤ 5"约束通过 SELECT COUNT(*) FROM project_view 判定
--     （单用户场景下最终一致性延迟可接受；若后续改多人协作改为同步计数表）
--   * task_count / done_count 字段留给 M2.2 Task 聚合事件接入后维护；
--     M2.1 阶段始终为 0
--   * Task 相关读模型（task_board_view / task_detail_view）延到 M2.2 再随 Task
--     聚合落地一起建，保持本次迁移聚焦在 Project 侧
-- ============================================================================

CREATE TABLE project_view (
    project_id      UUID            NOT NULL,
    name            VARCHAR(200)    NOT NULL,
    goal            TEXT,
    period          VARCHAR(100),
    task_count      INT             NOT NULL DEFAULT 0,
    done_count      INT             NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ     NOT NULL,
    updated_at      TIMESTAMPTZ     NOT NULL,

    CONSTRAINT pk_project_view PRIMARY KEY (project_id)
);

COMMENT ON TABLE  project_view               IS 'M1 读模型 — 项目卡片列表（Project 聚合事件投影结果）';
COMMENT ON COLUMN project_view.project_id    IS '项目聚合根 ID，来自 ProjectCreated.projectId';
COMMENT ON COLUMN project_view.name          IS '项目名称，最长 200，由 ProjectCreated / ProjectRenamed 维护';
COMMENT ON COLUMN project_view.goal          IS '项目目标（可空），由 ProjectCreated / ProjectGoalChanged 维护';
COMMENT ON COLUMN project_view.period        IS '项目周期（可空，自由文本如 "12 周"），由 ProjectCreated / ProjectPeriodChanged 维护';
COMMENT ON COLUMN project_view.task_count    IS '项目下任务总数；M2.2 Task 聚合接入后由任务事件投影维护';
COMMENT ON COLUMN project_view.done_count    IS '项目下已完成任务数；M2.2 Task 聚合接入后由任务事件投影维护';
COMMENT ON COLUMN project_view.created_at    IS '项目创建时间，来自 ProjectCreated.occurredAt';
COMMENT ON COLUMN project_view.updated_at    IS '最近一次变更时间，任一字段变更都会刷新';

-- 列表查询按最近活跃排序
CREATE INDEX idx_project_view_updated_at
    ON project_view (updated_at DESC);
