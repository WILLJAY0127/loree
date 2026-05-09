-- ============================================================================
-- V10 —— 用户设置（跨模块）+ 角色切换审计
--
-- 对齐 API 接口设计文档 §S5.2 GET/PUT /api/v1/settings 与 §S5.1 POST /role/switch。
-- 单用户开发态：单行 user_setting（id 恒为 1）；后续多租户可演进为 user_id PK。
-- ============================================================================

CREATE TABLE user_setting (
    id               SMALLINT       NOT NULL PRIMARY KEY CHECK (id = 1),
    retro_enabled    BOOLEAN        NOT NULL DEFAULT FALSE,
    stats_enabled    BOOLEAN        NOT NULL DEFAULT FALSE,
    inspection_day   VARCHAR(12)    NOT NULL DEFAULT 'SUNDAY',
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT chk_user_setting_inspection_day CHECK (inspection_day IN (
        'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'))
);

COMMENT ON TABLE user_setting IS '用户级功能开关与巡检日偏好（单用户占位）';

INSERT INTO user_setting (id) VALUES (1);


CREATE TABLE role_switch_audit (
    id           BIGSERIAL       PRIMARY KEY,
    from_role    VARCHAR(10),
    to_role      VARCHAR(10)     NOT NULL,
    switched_at  TIMESTAMPTZ     NOT NULL DEFAULT now(),
    CONSTRAINT chk_role_switch_from CHECK (from_role IS NULL OR from_role IN ('MIND', 'BODY')),
    CONSTRAINT chk_role_switch_to CHECK (to_role IN ('MIND', 'BODY'))
);

COMMENT ON TABLE role_switch_audit IS '角色切换审计 — POST /api/v1/role/switch 落库，便于后续服务端会话';

CREATE INDEX idx_role_switch_switched_at ON role_switch_audit (switched_at DESC);
