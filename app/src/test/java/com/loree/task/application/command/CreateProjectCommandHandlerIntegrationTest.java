package com.loree.task.application.command;

import com.loree.LoreeApplication;
import com.loree.task.domain.project.ProjectId;
import com.loree.task.domain.project.ProjectLimitExceededException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link CreateProjectCommandHandler} 端到端集成测试。
 *
 * <h3>验证链路</h3>
 * Command → Handler → Project 聚合 → EventStore → AFTER_COMMIT 投影 → project_view
 *
 * <h3>测试策略</h3>
 * 每个用例 TRUNCATE event_store + project_view，保证计数起点为 0；通过直接读
 * {@code project_view} 来校验投影结果，不借助后续 Commit 的 Query 代码。
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class CreateProjectCommandHandlerIntegrationTest {

    @Autowired
    private CreateProjectCommandHandler handler;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.update("TRUNCATE TABLE event_store RESTART IDENTITY CASCADE");
        jdbc.update("TRUNCATE TABLE project_view");
    }

    @Test
    @DisplayName("handle 成功：返回 ProjectId，event_store 有 1 条事件，project_view 行完整")
    void should_create_project_with_full_fields() {
        CreateProjectCommand cmd = new CreateProjectCommand("CS61A", "掌握递归", "12 周");

        ProjectId id = handler.handle(cmd);

        assertThat(id).isNotNull();

        Integer eventCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM event_store WHERE aggregate_id = ?",
                Integer.class, id.value());
        assertThat(eventCount).isOne();

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT * FROM project_view WHERE project_id = ?", id.value());
        assertThat(row.get("name")).isEqualTo("CS61A");
        assertThat(row.get("goal")).isEqualTo("掌握递归");
        assertThat(row.get("period")).isEqualTo("12 周");
        assertThat(((Number) row.get("task_count")).intValue()).isZero();
        assertThat(((Number) row.get("done_count")).intValue()).isZero();
    }

    @Test
    @DisplayName("handle 仅传必填 name：goal/period 在读模型中为 NULL")
    void should_create_project_with_name_only() {
        CreateProjectCommand cmd = new CreateProjectCommand("极简项目", null, null);

        ProjectId id = handler.handle(cmd);

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT * FROM project_view WHERE project_id = ?", id.value());
        assertThat(row.get("name")).isEqualTo("极简项目");
        assertThat(row.get("goal")).isNull();
        assertThat(row.get("period")).isNull();
    }

    @Test
    @DisplayName("goal/period 传入空白字符串应规整为 null 存入读模型")
    void should_normalize_blank_goal_and_period_to_null() {
        CreateProjectCommand cmd = new CreateProjectCommand("项目X", "   ", "");

        ProjectId id = handler.handle(cmd);

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT * FROM project_view WHERE project_id = ?", id.value());
        assertThat(row.get("goal")).isNull();
        assertThat(row.get("period")).isNull();
    }

    @Test
    @DisplayName("已有 5 个项目时再创建抛 ProjectLimitExceededException（不产生第 6 条事件）")
    void should_throw_when_project_limit_exceeded() {
        for (int i = 1; i <= 5; i++) {
            handler.handle(new CreateProjectCommand("项目-" + i, null, null));
        }
        assertThat(countProjects()).isEqualTo(5);

        CreateProjectCommand overflow = new CreateProjectCommand("超额项目", null, null);

        assertThatThrownBy(() -> handler.handle(overflow))
                .isInstanceOf(ProjectLimitExceededException.class)
                .hasMessageContaining("上限")
                .extracting("limit", "currentCount")
                .containsExactly(5, 5);

        assertThat(countProjects()).isEqualTo(5);
        Integer totalEvents = jdbc.queryForObject(
                "SELECT COUNT(*) FROM event_store", Integer.class);
        assertThat(totalEvents).isEqualTo(5);
    }

    @Test
    @DisplayName("空白 name 由聚合层 ProjectName VO 拒绝")
    void should_reject_blank_name_from_vo() {
        CreateProjectCommand cmd = new CreateProjectCommand("   ", null, null);

        assertThatThrownBy(() -> handler.handle(cmd))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("项目名称");

        assertThat(countProjects()).isZero();
    }

    private int countProjects() {
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM project_view", Integer.class);
        return c == null ? 0 : c;
    }
}
