package com.loree.task.application.query;

import com.loree.LoreeApplication;
import com.loree.task.application.command.CreateProjectCommand;
import com.loree.task.application.command.CreateProjectCommandHandler;
import com.loree.task.domain.project.ProjectId;
import com.loree.task.domain.project.ProjectNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link ListProjectsQueryHandler} / {@link GetProjectByIdQueryHandler} 集成测试。
 *
 * <p>借用 {@link CreateProjectCommandHandler} 写入真实数据后再通过查询 Handler 校验，
 * 保证写端 → 投影 → 读端整条链路的一致。
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class ProjectQueryHandlerIntegrationTest {

    @Autowired
    private CreateProjectCommandHandler createHandler;

    @Autowired
    private ListProjectsQueryHandler listHandler;

    @Autowired
    private GetProjectByIdQueryHandler getByIdHandler;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.update("TRUNCATE TABLE event_store RESTART IDENTITY CASCADE");
        jdbc.update("TRUNCATE TABLE project_view");
    }

    @Test
    @DisplayName("空库：ListProjectsQuery 返回空列表")
    void list_should_be_empty_when_no_project() {
        assertThat(listHandler.handle(ListProjectsQuery.INSTANCE)).isEmpty();
    }

    @Test
    @DisplayName("ListProjectsQuery 按 updated_at 倒序返回，字段与 Create 输入一致")
    void list_should_return_projects_ordered_by_updated_at_desc() throws InterruptedException {
        ProjectId first = createHandler.handle(new CreateProjectCommand("最早", "G1", "4 周"));
        Thread.sleep(5);
        ProjectId second = createHandler.handle(new CreateProjectCommand("中间", null, null));
        Thread.sleep(5);
        ProjectId third = createHandler.handle(new CreateProjectCommand("最新", "G3", "8 周"));

        List<ProjectView> views = listHandler.handle(ListProjectsQuery.INSTANCE);

        assertThat(views).hasSize(3);
        assertThat(views).extracting(ProjectView::projectId)
                .containsExactly(third.value(), second.value(), first.value());

        ProjectView latest = views.get(0);
        assertThat(latest.name()).isEqualTo("最新");
        assertThat(latest.goal()).isEqualTo("G3");
        assertThat(latest.period()).isEqualTo("8 周");
        assertThat(latest.taskCount()).isZero();
        assertThat(latest.doneCount()).isZero();
        assertThat(latest.createdAt()).isNotNull();
        assertThat(latest.updatedAt()).isNotNull();

        ProjectView middle = views.get(1);
        assertThat(middle.goal()).isNull();
        assertThat(middle.period()).isNull();
    }

    @Test
    @DisplayName("GetProjectByIdQuery 返回匹配 ID 的单个项目")
    void get_by_id_should_return_matching_project() {
        ProjectId id = createHandler.handle(new CreateProjectCommand("目标项目", "掌握递归", "12 周"));

        ProjectView view = getByIdHandler.handle(new GetProjectByIdQuery(id.value()));

        assertThat(view.projectId()).isEqualTo(id.value());
        assertThat(view.name()).isEqualTo("目标项目");
        assertThat(view.goal()).isEqualTo("掌握递归");
        assertThat(view.period()).isEqualTo("12 周");
    }

    @Test
    @DisplayName("GetProjectByIdQuery 对不存在 ID 抛 ProjectNotFoundException")
    void get_by_id_should_throw_when_not_found() {
        UUID unknown = UUID.randomUUID();

        assertThatThrownBy(() -> getByIdHandler.handle(new GetProjectByIdQuery(unknown)))
                .isInstanceOf(ProjectNotFoundException.class)
                .hasMessageContaining(unknown.toString())
                .extracting("projectId")
                .isEqualTo(unknown);
    }

    @Test
    @DisplayName("GetProjectByIdQuery 能找到已创建项目（列表中也在）")
    void get_by_id_and_list_should_be_consistent() {
        ProjectId id = createHandler.handle(new CreateProjectCommand("A", null, null));

        ProjectView single = getByIdHandler.handle(new GetProjectByIdQuery(id.value()));
        List<ProjectView> all = listHandler.handle(ListProjectsQuery.INSTANCE);

        assertThat(all).contains(single);
    }
}
