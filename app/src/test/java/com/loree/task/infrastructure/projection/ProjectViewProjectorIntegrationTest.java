package com.loree.task.infrastructure.projection;

import com.loree.LoreeApplication;
import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.project.ProjectEvent;
import com.loree.task.domain.project.ProjectGoal;
import com.loree.task.domain.project.ProjectId;
import com.loree.task.domain.project.ProjectName;
import com.loree.task.domain.project.ProjectPeriod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ProjectViewProjector} 端到端集成测试。
 *
 * <h3>测试链路</h3>
 * {@code EventStore.appendEvents(ProjectEvent)} → PostgreSQL 事务提交 →
 * {@code ApplicationEventPublisher} → {@code @TransactionalEventListener(AFTER_COMMIT)} →
 * {@link ProjectViewRepository} SQL → 断言 {@code project_view} 表状态。
 *
 * <p>验证的是整条 CQRS 投影链路，而不只是单独的 Projector 单元。
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class ProjectViewProjectorIntegrationTest {

    private static final String AGG_TYPE = "Project";

    @Autowired
    private EventStore eventStore;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.update("TRUNCATE TABLE event_store RESTART IDENTITY CASCADE");
        jdbc.update("TRUNCATE TABLE project_view");
    }

    @Test
    @DisplayName("ProjectCreated 事件应插入 project_view 行，task_count/done_count 为 0")
    void should_insert_row_on_project_created() {
        ProjectId id = ProjectId.newId();
        ProjectEvent.Created created = ProjectEvent.Created.now(
                id,
                ProjectName.of("CS61A"),
                ProjectGoal.ofNullable("掌握递归与高阶函数"),
                ProjectPeriod.ofNullable("12 周")
        );

        eventStore.appendEvents(AGG_TYPE, id.value(), 0, List.of(created));

        Map<String, Object> row = findRow(id);
        assertThat(row.get("name")).isEqualTo("CS61A");
        assertThat(row.get("goal")).isEqualTo("掌握递归与高阶函数");
        assertThat(row.get("period")).isEqualTo("12 周");
        assertThat(((Number) row.get("task_count")).intValue()).isZero();
        assertThat(((Number) row.get("done_count")).intValue()).isZero();
        assertThatTimestampMatches(row.get("created_at"), created.occurredAt());
        assertThatTimestampMatches(row.get("updated_at"), created.occurredAt());
    }

    @Test
    @DisplayName("ProjectCreated 允许 goal/period 为 null，对应列应为 NULL")
    void should_allow_null_goal_and_period_on_created() {
        ProjectId id = ProjectId.newId();
        ProjectEvent.Created created = ProjectEvent.Created.now(
                id,
                ProjectName.of("极简项目"),
                null,
                null
        );

        eventStore.appendEvents(AGG_TYPE, id.value(), 0, List.of(created));

        Map<String, Object> row = findRow(id);
        assertThat(row.get("goal")).isNull();
        assertThat(row.get("period")).isNull();
    }

    @Test
    @DisplayName("ProjectRenamed 事件应更新 name 并刷新 updated_at")
    void should_update_name_on_project_renamed() {
        ProjectId id = ProjectId.newId();
        ProjectEvent.Created created = ProjectEvent.Created.now(
                id, ProjectName.of("原名"), null, null);
        ProjectEvent.Renamed renamed = ProjectEvent.Renamed.now(
                id, ProjectName.of("新名"));

        eventStore.appendEvents(AGG_TYPE, id.value(), 0, List.of(created, renamed));

        Map<String, Object> row = findRow(id);
        assertThat(row.get("name")).isEqualTo("新名");
        assertThatTimestampMatches(row.get("updated_at"), renamed.occurredAt());
        assertThatTimestampMatches(row.get("created_at"), created.occurredAt());
    }

    @Test
    @DisplayName("ProjectGoalChanged 应更新 goal；null 值应把目标清空")
    void should_update_and_clear_goal() {
        ProjectId id = ProjectId.newId();
        ProjectEvent.Created created = ProjectEvent.Created.now(
                id, ProjectName.of("P"), ProjectGoal.ofNullable("旧目标"), null);
        ProjectEvent.GoalChanged changeGoal = ProjectEvent.GoalChanged.now(
                id, ProjectGoal.ofNullable("新目标"));

        eventStore.appendEvents(AGG_TYPE, id.value(), 0, List.of(created, changeGoal));
        assertThat(findRow(id).get("goal")).isEqualTo("新目标");

        ProjectEvent.GoalChanged clearGoal = ProjectEvent.GoalChanged.now(id, null);
        eventStore.appendEvents(AGG_TYPE, id.value(), 2, List.of(clearGoal));

        assertThat(findRow(id).get("goal")).isNull();
    }

    @Test
    @DisplayName("ProjectPeriodChanged 应更新 period；null 值应把周期清空")
    void should_update_and_clear_period() {
        ProjectId id = ProjectId.newId();
        ProjectEvent.Created created = ProjectEvent.Created.now(
                id, ProjectName.of("P"), null, ProjectPeriod.ofNullable("4 周"));
        ProjectEvent.PeriodChanged changePeriod = ProjectEvent.PeriodChanged.now(
                id, ProjectPeriod.ofNullable("8 周"));

        eventStore.appendEvents(AGG_TYPE, id.value(), 0, List.of(created, changePeriod));
        assertThat(findRow(id).get("period")).isEqualTo("8 周");

        ProjectEvent.PeriodChanged clearPeriod = ProjectEvent.PeriodChanged.now(id, null);
        eventStore.appendEvents(AGG_TYPE, id.value(), 2, List.of(clearPeriod));

        assertThat(findRow(id).get("period")).isNull();
    }

    @Test
    @DisplayName("ProjectDeleted 应从 project_view 移除对应行")
    void should_remove_row_on_project_deleted() {
        ProjectId id = ProjectId.newId();
        ProjectEvent.Created created = ProjectEvent.Created.now(
                id, ProjectName.of("待删项目"), null, null);
        ProjectEvent.Deleted deleted = ProjectEvent.Deleted.now(id);

        eventStore.appendEvents(AGG_TYPE, id.value(), 0, List.of(created, deleted));

        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM project_view WHERE project_id = ?",
                Integer.class, id.value());
        assertThat(count).isZero();
    }

    @Test
    @DisplayName("全链路：Created + Renamed + GoalChanged + PeriodChanged 一次性追加")
    void should_apply_full_lifecycle_in_single_batch() {
        ProjectId id = ProjectId.newId();
        ProjectEvent.Created created = ProjectEvent.Created.now(
                id, ProjectName.of("N0"), ProjectGoal.ofNullable("G0"), ProjectPeriod.ofNullable("P0"));
        ProjectEvent.Renamed renamed = ProjectEvent.Renamed.now(id, ProjectName.of("N1"));
        ProjectEvent.GoalChanged goalChanged = ProjectEvent.GoalChanged.now(id, ProjectGoal.ofNullable("G1"));
        ProjectEvent.PeriodChanged periodChanged = ProjectEvent.PeriodChanged.now(id, ProjectPeriod.ofNullable("P1"));

        eventStore.appendEvents(AGG_TYPE, id.value(), 0,
                List.of(created, renamed, goalChanged, periodChanged));

        Map<String, Object> row = findRow(id);
        assertThat(row.get("name")).isEqualTo("N1");
        assertThat(row.get("goal")).isEqualTo("G1");
        assertThat(row.get("period")).isEqualTo("P1");
        assertThatTimestampMatches(row.get("updated_at"), periodChanged.occurredAt());
    }

    private Map<String, Object> findRow(ProjectId id) {
        return jdbc.queryForMap(
                "SELECT * FROM project_view WHERE project_id = ?", id.value());
    }

    /**
     * 比较数据库返回的 Timestamp 与 Java Instant。
     *
     * <p>PG timestamptz 理论精度为微秒，但不同操作系统 / JDBC 驱动 / 时区设置下
     * 实测会出现亚毫秒级偏差；对于投影场景（人读时间戳），毫秒精度已足够验证
     * 正确性且不会引入 flaky。
     */
    private static void assertThatTimestampMatches(Object dbValue, Instant expected) {
        assertThat(dbValue).isInstanceOf(Timestamp.class);
        Instant actual = ((Timestamp) dbValue).toInstant().truncatedTo(ChronoUnit.MILLIS);
        assertThat(actual).isEqualTo(expected.truncatedTo(ChronoUnit.MILLIS));
    }
}
