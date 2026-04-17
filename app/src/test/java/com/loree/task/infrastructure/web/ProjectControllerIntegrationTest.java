package com.loree.task.infrastructure.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.loree.LoreeApplication;
import com.loree.task.application.command.CreateProjectCommand;
import com.loree.task.application.command.CreateProjectCommandHandler;
import com.loree.task.application.port.TaskExistenceChecker;
import com.loree.task.domain.project.ProjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ProjectController 端到端集成测试 —— M2.1 Commit 8 验收。
 *
 * <p>一次性验证：
 * <ul>
 *   <li>Filter + AOP：{@code X-Current-Role} 头缺失 / 不匹配分别返回 40302 / 40301</li>
 *   <li>@Valid 校验：name 空白 / 超长 → 40000</li>
 *   <li>Controller → Command → Handler → EventStore → Projection 全链路</li>
 *   <li>{@link ProjectExceptionHandler}：404 / 409 精确映射</li>
 *   <li>成功响应的 {@code code} / {@code data} / Location 头</li>
 * </ul>
 */
@SpringBootTest(classes = LoreeApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProjectControllerIntegrationTest {

    private static final String HEADER_ROLE = "X-Current-Role";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired CreateProjectCommandHandler createHandler;

    @MockBean TaskExistenceChecker taskExistenceChecker;

    @BeforeEach
    void reset() {
        jdbc.update("TRUNCATE TABLE event_store RESTART IDENTITY CASCADE");
        jdbc.update("TRUNCATE TABLE project_view");
    }

    // ============================================================
    // POST /api/v1/projects —— 创建
    // ============================================================

    @Test
    @DisplayName("POST /projects: MIND + 合法 body → 201 + Location + projectId")
    void createProject_with_mind_should_return_201() throws Exception {
        String body = json.writeValueAsString(
                new CreateProjectRequest("CS61A 编程", "掌握递归与高阶函数", "12 周"));

        mockMvc.perform(post("/api/v1/projects")
                        .header(HEADER_ROLE, "MIND")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.projectId").isString())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    @DisplayName("POST /projects: BODY 角色 → 40301")
    void createProject_with_body_should_return_40301() throws Exception {
        String body = json.writeValueAsString(
                new CreateProjectRequest("X", null, null));

        mockMvc.perform(post("/api/v1/projects")
                        .header(HEADER_ROLE, "BODY")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40301));
    }

    @Test
    @DisplayName("POST /projects: 缺少 Role 头 → 40302")
    void createProject_without_header_should_return_40302() throws Exception {
        String body = json.writeValueAsString(
                new CreateProjectRequest("X", null, null));

        mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40302));
    }

    @Test
    @DisplayName("POST /projects: name 空白 → 40000 字段校验失败")
    void createProject_with_blank_name_should_return_40000() throws Exception {
        String body = json.writeValueAsString(
                new CreateProjectRequest("   ", "目标", "12 周"));

        mockMvc.perform(post("/api/v1/projects")
                        .header(HEADER_ROLE, "MIND")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000))
                .andExpect(jsonPath("$.detail.fieldErrors").isArray());
    }

    @Test
    @DisplayName("POST /projects: 已达上限 → 40901")
    void createProject_when_limit_reached_should_return_40901() throws Exception {
        for (int i = 1; i <= 5; i++) {
            createHandler.handle(new CreateProjectCommand("P" + i, null, null));
        }

        String body = json.writeValueAsString(
                new CreateProjectRequest("第 6 个项目", null, null));

        mockMvc.perform(post("/api/v1/projects")
                        .header(HEADER_ROLE, "MIND")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40901))
                .andExpect(jsonPath("$.detail.limit").value(5))
                .andExpect(jsonPath("$.detail.currentCount").value(5));
    }

    // ============================================================
    // GET /api/v1/projects —— 列表
    // ============================================================

    @Test
    @DisplayName("GET /projects: BODY 角色也可访问 → 200 列表按 updated_at DESC")
    void listProjects_should_return_all_in_desc_order() throws Exception {
        createHandler.handle(new CreateProjectCommand("早建的", null, null));
        try { Thread.sleep(10); } catch (InterruptedException ignored) {}
        createHandler.handle(new CreateProjectCommand("晚建的", null, null));

        mockMvc.perform(get("/api/v1/projects").header(HEADER_ROLE, "BODY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].name").value("晚建的"))
                .andExpect(jsonPath("$.data[1].name").value("早建的"));
    }

    @Test
    @DisplayName("GET /projects/{id}: MIND + 存在 → 200，字段完整")
    void getProjectById_with_existing_id_should_return_full_view() throws Exception {
        ProjectId id = createHandler.handle(
                new CreateProjectCommand("Algo Prep", "竞赛冲刺", "8 周"));

        mockMvc.perform(get("/api/v1/projects/{id}", id.value())
                        .header(HEADER_ROLE, "MIND"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.projectId").value(id.value().toString()))
                .andExpect(jsonPath("$.data.name").value("Algo Prep"))
                .andExpect(jsonPath("$.data.goal").value("竞赛冲刺"))
                .andExpect(jsonPath("$.data.period").value("8 周"))
                .andExpect(jsonPath("$.data.taskCount").value(0))
                .andExpect(jsonPath("$.data.doneCount").value(0))
                .andExpect(jsonPath("$.data.createdAt").exists())
                .andExpect(jsonPath("$.data.updatedAt").exists());
    }

    @Test
    @DisplayName("GET /projects/{id}: 不存在 → 40401")
    void getProjectById_with_missing_id_should_return_40401() throws Exception {
        UUID missing = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/projects/{id}", missing)
                        .header(HEADER_ROLE, "MIND"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40401))
                .andExpect(jsonPath("$.detail.projectId").value(missing.toString()));
    }

    // ============================================================
    // PUT /api/v1/projects/{id}/name —— 重命名
    // ============================================================

    @Test
    @DisplayName("PUT /{id}/name: 合法新名 → 200，再查询已生效")
    void renameProject_should_update_name() throws Exception {
        ProjectId id = createHandler.handle(new CreateProjectCommand("旧名", null, null));

        mockMvc.perform(put("/api/v1/projects/{id}/name", id.value())
                        .header(HEADER_ROLE, "MIND")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new UpdateProjectNameRequest("新名"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/v1/projects/{id}", id.value())
                        .header(HEADER_ROLE, "MIND"))
                .andExpect(jsonPath("$.data.name").value("新名"));
    }

    @Test
    @DisplayName("PUT /{id}/name: 空白 name → 40000")
    void renameProject_with_blank_should_return_40000() throws Exception {
        ProjectId id = createHandler.handle(new CreateProjectCommand("旧名", null, null));

        mockMvc.perform(put("/api/v1/projects/{id}/name", id.value())
                        .header(HEADER_ROLE, "MIND")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "   "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));
    }

    @Test
    @DisplayName("PUT /{id}/name: 项目不存在 → 40401")
    void renameProject_with_missing_id_should_return_40401() throws Exception {
        UUID missing = UUID.randomUUID();

        mockMvc.perform(put("/api/v1/projects/{id}/name", missing)
                        .header(HEADER_ROLE, "MIND")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new UpdateProjectNameRequest("新名"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40401));
    }

    // ============================================================
    // PUT /api/v1/projects/{id}/goal —— 修改目标
    // ============================================================

    @Test
    @DisplayName("PUT /{id}/goal: 设置新目标 → 200")
    void changeProjectGoal_should_update() throws Exception {
        ProjectId id = createHandler.handle(new CreateProjectCommand("P1", null, null));

        mockMvc.perform(put("/api/v1/projects/{id}/goal", id.value())
                        .header(HEADER_ROLE, "MIND")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new UpdateProjectGoalRequest("新目标"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/projects/{id}", id.value())
                        .header(HEADER_ROLE, "MIND"))
                .andExpect(jsonPath("$.data.goal").value("新目标"));
    }

    @Test
    @DisplayName("PUT /{id}/goal: null 清空目标 → 200，响应中 goal 字段省略")
    void changeProjectGoal_null_should_clear() throws Exception {
        ProjectId id = createHandler.handle(new CreateProjectCommand("P1", "原目标", null));

        mockMvc.perform(put("/api/v1/projects/{id}/goal", id.value())
                        .header(HEADER_ROLE, "MIND")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"goal\":null}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/projects/{id}", id.value())
                        .header(HEADER_ROLE, "MIND"))
                .andExpect(jsonPath("$.data.goal").doesNotExist());
    }

    // ============================================================
    // PUT /api/v1/projects/{id}/period —— 修改周期
    // ============================================================

    @Test
    @DisplayName("PUT /{id}/period: 设置新周期 → 200")
    void changeProjectPeriod_should_update() throws Exception {
        ProjectId id = createHandler.handle(new CreateProjectCommand("P1", null, null));

        mockMvc.perform(put("/api/v1/projects/{id}/period", id.value())
                        .header(HEADER_ROLE, "MIND")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new UpdateProjectPeriodRequest("16 周"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/projects/{id}", id.value())
                        .header(HEADER_ROLE, "MIND"))
                .andExpect(jsonPath("$.data.period").value("16 周"));
    }

    // ============================================================
    // DELETE /api/v1/projects/{id} —— 删除
    // ============================================================

    @Test
    @DisplayName("DELETE /{id}: 无关联任务 → 204")
    void deleteProject_without_tasks_should_return_204() throws Exception {
        when(taskExistenceChecker.hasTasksForProject(any())).thenReturn(false);
        ProjectId id = createHandler.handle(new CreateProjectCommand("P1", null, null));

        mockMvc.perform(delete("/api/v1/projects/{id}", id.value())
                        .header(HEADER_ROLE, "MIND"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/projects/{id}", id.value())
                        .header(HEADER_ROLE, "MIND"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40401));
    }

    @Test
    @DisplayName("DELETE /{id}: 存在关联任务 → 40902")
    void deleteProject_with_tasks_should_return_40902() throws Exception {
        when(taskExistenceChecker.hasTasksForProject(any())).thenReturn(true);
        ProjectId id = createHandler.handle(new CreateProjectCommand("P1", null, null));

        mockMvc.perform(delete("/api/v1/projects/{id}", id.value())
                        .header(HEADER_ROLE, "MIND"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40902))
                .andExpect(jsonPath("$.detail.projectId").value(id.value().toString()));
    }

    @Test
    @DisplayName("DELETE /{id}: 项目不存在 → 40401")
    void deleteProject_with_missing_id_should_return_40401() throws Exception {
        UUID missing = UUID.randomUUID();

        mockMvc.perform(delete("/api/v1/projects/{id}", missing)
                        .header(HEADER_ROLE, "MIND"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40401));
    }
}
