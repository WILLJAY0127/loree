-- ============================================================================
-- V2 —— Spring Modulith 事件发布注册表
--
-- 由 spring-modulith-starter-jdbc 管理，保证跨模块领域事件的 at-least-once 投递。
-- 表结构必须严格匹配 Modulith 1.2 的 DDL，否则 JDBC 适配器启动时报错。
--
-- 投递流程：
--   1. 应用 publish 事件 → Modulith 先写入本表（未完成状态）
--   2. 监听器异步消费，成功后 UPDATE completion_date
--   3. 若应用重启，Modulith 重投所有 completion_date IS NULL 的记录
-- ============================================================================

CREATE TABLE event_publication (
    id               UUID            NOT NULL,
    listener_id      VARCHAR(512)    NOT NULL,
    event_type       VARCHAR(512)    NOT NULL,
    serialized_event TEXT            NOT NULL,
    publication_date TIMESTAMPTZ     NOT NULL,
    completion_date  TIMESTAMPTZ,

    CONSTRAINT pk_event_publication PRIMARY KEY (id)
);

COMMENT ON TABLE  event_publication                     IS 'Spring Modulith 事件发布注册表 — 保证跨模块事件可靠投递';
COMMENT ON COLUMN event_publication.listener_id         IS '监听器标识，格式通常为 beanName::methodName';
COMMENT ON COLUMN event_publication.event_type          IS '事件的 Java 全限定类名';
COMMENT ON COLUMN event_publication.serialized_event    IS 'Jackson 序列化后的事件 JSON';
COMMENT ON COLUMN event_publication.completion_date     IS 'NULL 表示未完成，Modulith 重启时会重投';

-- 部分索引：Modulith 启动时扫描未完成记录的高频查询
CREATE INDEX idx_event_publication_incomplete
    ON event_publication (completion_date)
    WHERE completion_date IS NULL;
