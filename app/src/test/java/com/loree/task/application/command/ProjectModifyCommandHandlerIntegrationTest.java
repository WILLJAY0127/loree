package com.loree.task.application.command;

import com.loree.LoreeApplication;
import com.loree.task.application.port.TaskExistenceChecker;
import com.loree.task.application.query.GetProjectByIdQuery;
import com.loree.task.application.query.GetProjectByIdQueryHandler;
import com.loree.task.application.query.ProjectView;
import com.loree.task.domain.project.ProjectDeletedException;
import com.loree.task.domain.project.ProjectHasTasksException;
import com.loree.task.domain.project.ProjectId;
import com.loree.task.domain.project.ProjectNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Rename / ChangeGoal / ChangePeriod / Delete 四个修改命令 Handler 的端到端集成测试。
 *
 * <p>使用 {@link MockBean} 替换 {@link TaskExistenceChecker}，方便切换"有无任务"
 * 场景；默认 Mockito 对 boolean 方法返回 false，与 Noop 实现行为一致，不影响其它用例。
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class ProjectModifyCommandHandlerIntegrationTest {

    @Autowired CreateProjectCommandHandler createHandler;
    @Autowired RenameProjectCommandHandler renameHandler;
    @Autowired ChangeProjectGoalCommandHandler changeGoalHandler;
    @Autowired ChangeProjectPeriodCommandHandler changePeriodHandler;
    @Autowired DeleteProjectCommandHandler deleteHandler;
    @Autowired GetProjectByIdQueryHandler getByIdHandler;
    @Autowired JdbcTemplate jdbc;

    @MockBean TaskExistenceChecker taskExistenceChecker;

    @BeforeEach
    void reset() {
        jdbc.update("TRUNCATE TABLE event_store RESTART IDENTITY CASCADE");
        jdbc.update("TRUNCATE TABLE project_view");
    }

    // === Rename ===

    @Test
    @DisplayName("Rename：更新 name + 追加事件 + 投影刷新")
    void rename_should_update_name_and_view() {
        ProjectId id = createHandler.handle(new CreateProjectCommand("原名", null, null));

        renameHandler.handle(new RenameProjectCommand(id.value(), "新名"));

        ProjectView v = getByIdHandler.handle(new GetProjectByIdQuery(id.value()));
        assertThat(v.name()).isEqualTo("新名");
        assertThat(eventCountOf(id)).isEqualTo(2);
    }

    @Test
    @DisplayName("Rename 相同名字幂等：不追加新事件，版本不变")
    void rename_with_same_name_is_idempotent() {
        ProjectId id = createHandler.handle(new CreateProjectCommand("不变", null, null));

        renameHandler.handle(new RenameProjectCommand(id.value(), "不变"));

        assertThat(eventCountOf(id)).isOne();
    }

    @Test
    @DisplayName("Rename 不存在的项目 → ProjectNotFoundException")
    void rename_should_throw_when_project_missing() {
        UUID ghost = UUID.randomUUID();
        assertThatThrownBy(() ->
                renameHandler.handle(new RenameProjectCommand(ghost, "无所谓")))
                .isInstanceOf(ProjectNotFoundException.class);
    }

    // === ChangeGoal ===

    @Test
    @DisplayName("ChangeGoal 设值 → 读模型 goal 更新")
    void change_goal_should_update_value() {
        ProjectId id = createHandler.handle(new CreateProjectCommand("P", "旧目标", null));

        changeGoalHandler.handle(new ChangeProjectGoalCommand(id.value(), "新目标"));

        assertThat(getByIdHandler.handle(new GetProjectByIdQuery(id.value())).goal())
                .isEqualTo("新目标");
    }

    @Test
    @DisplayName("ChangeGoal 传 null/空白 → 清空目标（goal 列为 NULL）")
    void change_goal_with_blank_clears_goal() {
        ProjectId id = createHandler.handle(new CreateProjectCommand("P", "有目标", null));

        changeGoalHandler.handle(new ChangeProjectGoalCommand(id.value(), "   "));

        assertThat(getByIdHandler.handle(new GetProjectByIdQuery(id.value())).goal())
                .isNull();
    }

    // === ChangePeriod ===

    @Test
    @DisplayName("ChangePeriod 设值 / 清空")
    void change_period_set_and_clear() {
        ProjectId id = createHandler.handle(new CreateProjectCommand("P", null, "4 周"));

        changePeriodHandler.handle(new ChangeProjectPeriodCommand(id.value(), "8 周"));
        assertThat(getByIdHandler.handle(new GetProjectByIdQuery(id.value())).period())
                .isEqualTo("8 周");

        changePeriodHandler.handle(new ChangeProjectPeriodCommand(id.value(), null));
        assertThat(getByIdHandler.handle(new GetProjectByIdQuery(id.value())).period())
                .isNull();
    }

    // === Deleted project protection ===

    @Test
    @DisplayName("已删除项目再 Rename → ProjectDeletedException")
    void rename_on_deleted_project_throws() {
        ProjectId id = createHandler.handle(new CreateProjectCommand("待删", null, null));
        deleteHandler.handle(new DeleteProjectCommand(id.value()));

        assertThatThrownBy(() ->
                renameHandler.handle(new RenameProjectCommand(id.value(), "改不了")))
                .isInstanceOf(ProjectDeletedException.class);
    }

    // === Delete ===

    @Test
    @DisplayName("Delete：追加 Deleted 事件 + project_view 行被移除")
    void delete_should_remove_row_from_view() {
        ProjectId id = createHandler.handle(new CreateProjectCommand("待删", null, null));

        deleteHandler.handle(new DeleteProjectCommand(id.value()));

        Integer viewCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM project_view WHERE project_id = ?",
                Integer.class, id.value());
        assertThat(viewCount).isZero();
        assertThat(eventCountOf(id)).isEqualTo(2);
    }

    @Test
    @DisplayName("Delete 已删除的项目：幂等静默返回，不产生新事件")
    void delete_deleted_project_is_idempotent() {
        ProjectId id = createHandler.handle(new CreateProjectCommand("待删", null, null));
        deleteHandler.handle(new DeleteProjectCommand(id.value()));
        assertThat(eventCountOf(id)).isEqualTo(2);

        deleteHandler.handle(new DeleteProjectCommand(id.value()));
        assertThat(eventCountOf(id)).isEqualTo(2);
    }

    @Test
    @DisplayName("Delete 不存在的项目 → ProjectNotFoundException")
    void delete_missing_project_throws() {
        UUID ghost = UUID.randomUUID();
        assertThatThrownBy(() -> deleteHandler.handle(new DeleteProjectCommand(ghost)))
                .isInstanceOf(ProjectNotFoundException.class);
    }

    @Test
    @DisplayName("Delete 项目下有任务 → ProjectHasTasksException，不产生事件")
    void delete_with_tasks_throws_project_has_tasks() {
        ProjectId id = createHandler.handle(new CreateProjectCommand("有任务", null, null));
        when(taskExistenceChecker.hasTasksForProject(any(UUID.class))).thenReturn(true);

        assertThatThrownBy(() -> deleteHandler.handle(new DeleteProjectCommand(id.value())))
                .isInstanceOf(ProjectHasTasksException.class)
                .hasMessageContaining(id.value().toString());

        assertThat(eventCountOf(id)).isOne();
    }

    private int eventCountOf(ProjectId id) {
        Integer c = jdbc.queryForObject(
                "SELECT COUNT(*) FROM event_store WHERE aggregate_id = ?",
                Integer.class, id.value());
        return c == null ? 0 : c;
    }
}
