-- 知鹿 Loree MVP 基线（schema: loree_mvp）
-- 与旧模块的 public 表完全隔离，仅追加，不修改历史迁移。

CREATE TABLE repository_config (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(120)  NOT NULL UNIQUE,
    url             VARCHAR(1000) NOT NULL,
    branch          VARCHAR(120)  NOT NULL DEFAULT 'main',
    local_path      VARCHAR(1000),
    source_include  TEXT,
    source_exclude  TEXT,
    enabled         BOOLEAN       NOT NULL DEFAULT TRUE,
    last_sync_at    TIMESTAMPTZ,
    last_commit     VARCHAR(80),
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE project (
    id               BIGSERIAL PRIMARY KEY,
    name             VARCHAR(120) NOT NULL,
    goal             TEXT,
    repository_id    BIGINT REFERENCES repository_config (id) ON DELETE SET NULL,
    source_root      VARCHAR(500),
    enable_review    BOOLEAN      NOT NULL DEFAULT TRUE,
    enable_report    BOOLEAN      NOT NULL DEFAULT FALSE,
    enable_portfolio BOOLEAN      NOT NULL DEFAULT FALSE,
    status           VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE sync_run (
    id            BIGSERIAL PRIMARY KEY,
    repository_id BIGINT      NOT NULL REFERENCES repository_config (id) ON DELETE CASCADE,
    started_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    finished_at   TIMESTAMPTZ,
    status        VARCHAR(20) NOT NULL DEFAULT 'RUNNING'
        CHECK (status IN ('RUNNING', 'SUCCESS', 'FAILED')),
    commit_hash   VARCHAR(80),
    added         INT         NOT NULL DEFAULT 0,
    updated       INT         NOT NULL DEFAULT 0,
    deleted       INT         NOT NULL DEFAULT 0,
    error         TEXT
);

CREATE TABLE source_index (
    id               BIGSERIAL PRIMARY KEY,
    repository_id    BIGINT       NOT NULL REFERENCES repository_config (id) ON DELETE CASCADE,
    path             VARCHAR(1000) NOT NULL,
    title            VARCHAR(500),
    frontmatter_json TEXT,
    tags             VARCHAR(1000),
    excerpt          TEXT,
    content_hash     VARCHAR(64),
    size_bytes       BIGINT,
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (repository_id, path)
);

CREATE TABLE task (
    id           BIGSERIAL PRIMARY KEY,
    project_id   BIGINT       NOT NULL REFERENCES project (id) ON DELETE CASCADE,
    title        VARCHAR(300) NOT NULL,
    description  TEXT,
    type         VARCHAR(20)  NOT NULL
        CHECK (type IN ('DAILY', 'OUTCOME')),
    outcome_type VARCHAR(20)
        CHECK (outcome_type IN ('NOTE', 'CODE', 'COMMIT', 'LINK', 'TEXT', 'PORTFOLIO')),
    status       VARCHAR(20)  NOT NULL DEFAULT 'TODO'
        CHECK (status IN ('TODO', 'IN_PROGRESS', 'DONE')),
    source_file  VARCHAR(1000),
    source_week  VARCHAR(120),
    source_index INT,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    completed_at TIMESTAMPTZ,
    deleted_at   TIMESTAMPTZ
);

CREATE TABLE outcome (
    id           BIGSERIAL PRIMARY KEY,
    task_id      BIGINT      NOT NULL REFERENCES task (id) ON DELETE CASCADE,
    project_id   BIGINT      NOT NULL REFERENCES project (id) ON DELETE CASCADE,
    type         VARCHAR(20) NOT NULL
        CHECK (type IN ('NOTE', 'CODE', 'COMMIT', 'LINK', 'TEXT', 'PORTFOLIO')),
    value        TEXT        NOT NULL,
    note         TEXT,
    is_portfolio BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE review_node (
    id             BIGSERIAL PRIMARY KEY,
    project_id     BIGINT REFERENCES project (id) ON DELETE SET NULL,
    question       TEXT        NOT NULL,
    answer         TEXT        NOT NULL,
    source_type    VARCHAR(20) NOT NULL DEFAULT 'MANUAL'
        CHECK (source_type IN ('MANUAL', 'EXCERPT', 'AI')),
    repository_id  BIGINT REFERENCES repository_config (id) ON DELETE SET NULL,
    source_path    VARCHAR(1000),
    source_excerpt TEXT,
    interval_days  INT         NOT NULL DEFAULT 1,
    next_due_at    DATE        NOT NULL DEFAULT CURRENT_DATE,
    review_count   INT         NOT NULL DEFAULT 0,
    state          VARCHAR(20) NOT NULL DEFAULT 'NEW'
        CHECK (state IN ('NEW', 'LEARNING', 'PAUSED')),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE review_log (
    id              BIGSERIAL PRIMARY KEY,
    node_id         BIGINT      NOT NULL REFERENCES review_node (id) ON DELETE CASCADE,
    result          VARCHAR(20) NOT NULL
        CHECK (result IN ('REMEMBER', 'FUZZY', 'FORGOT')),
    reviewed_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    interval_before INT         NOT NULL,
    interval_after  INT         NOT NULL,
    duration_ms     INT
);

CREATE TABLE app_setting (
    setting_key   VARCHAR(120) PRIMARY KEY,
    setting_value TEXT         NOT NULL,
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_task_project_status ON task (project_id, status) WHERE deleted_at IS NULL;
CREATE INDEX idx_task_source ON task (source_file, source_index) WHERE deleted_at IS NULL;
CREATE INDEX idx_outcome_project_created ON outcome (project_id, created_at DESC);
CREATE INDEX idx_review_node_due ON review_node (next_due_at) WHERE state <> 'PAUSED';
CREATE INDEX idx_review_log_node ON review_log (node_id, reviewed_at DESC);
CREATE INDEX idx_source_index_repo_path ON source_index (repository_id, path);

INSERT INTO app_setting (setting_key, setting_value) VALUES
    ('review.daily_limit', '20'),
    ('review.initial_interval_days', '1'),
    ('review.max_interval_days', '60');
