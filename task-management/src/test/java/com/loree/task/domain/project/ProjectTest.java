package com.loree.task.domain.project;

import com.loree.shared.domain.DomainEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Project 聚合根单元测试。
 *
 * <p>纯 Java 领域代码，不加载 Spring 上下文；验证聚合不变量、事件生成、状态重放与幂等。
 */
class ProjectTest {

    private static ProjectName name(String s) {
        return ProjectName.of(s);
    }

    @Nested
    @DisplayName("值对象不变量")
    class ValueObjects {

        @Test
        @DisplayName("ProjectName 拒绝 null / 空白 / 超长")
        void name_rejects_invalid() {
            assertThatThrownBy(() -> new ProjectName(null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new ProjectName("   "))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new ProjectName("x".repeat(ProjectName.MAX_LENGTH + 1)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("ProjectName 构造时自动 trim")
        void name_trims_whitespace() {
            assertThat(new ProjectName("  CS61A  ").value()).isEqualTo("CS61A");
        }

        @Test
        @DisplayName("ProjectGoal.ofNullable 规整空白为 null")
        void goal_normalizes_blank_to_null() {
            assertThat(ProjectGoal.ofNullable(null)).isNull();
            assertThat(ProjectGoal.ofNullable("")).isNull();
            assertThat(ProjectGoal.ofNullable("   ")).isNull();
            assertThat(ProjectGoal.ofNullable("掌握递归")).isEqualTo(new ProjectGoal("掌握递归"));
        }

        @Test
        @DisplayName("ProjectGoal 超长抛异常")
        void goal_rejects_too_long() {
            assertThatThrownBy(() -> new ProjectGoal("x".repeat(ProjectGoal.MAX_LENGTH + 1)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("ProjectPeriod 超长抛异常")
        void period_rejects_too_long() {
            assertThatThrownBy(() -> new ProjectPeriod("x".repeat(ProjectPeriod.MAX_LENGTH + 1)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("ProjectId.newId 每次不同")
        void project_id_is_unique() {
            assertThat(ProjectId.newId()).isNotEqualTo(ProjectId.newId());
        }
    }

    @Nested
    @DisplayName("create —— 新建项目")
    class Create {

        @Test
        @DisplayName("产出 1 条 Created 事件，版本号变为 1")
        void emits_created_event() {
            ProjectId id = ProjectId.newId();
            Project project = Project.create(id, name("CS61A"),
                    new ProjectGoal("掌握递归"), new ProjectPeriod("12 周"));

            assertThat(project.version()).isEqualTo(1);
            assertThat(project.getUncommittedEvents()).hasSize(1);

            DomainEvent event = project.getUncommittedEvents().get(0);
            assertThat(event).isInstanceOfSatisfying(ProjectEvent.Created.class, created -> {
                assertThat(created.projectId()).isEqualTo(id);
                assertThat(created.name().value()).isEqualTo("CS61A");
                assertThat(created.goal().value()).isEqualTo("掌握递归");
                assertThat(created.period().value()).isEqualTo("12 周");
                assertThat(created.occurredAt()).isNotNull();
            });
        }

        @Test
        @DisplayName("goal / period 允许为 null")
        void allows_null_goal_and_period() {
            Project project = Project.create(ProjectId.newId(), name("N"), null, null);

            assertThat(project.goal()).isEmpty();
            assertThat(project.period()).isEmpty();
        }
    }

    @Nested
    @DisplayName("命令方法 —— 改名 / 改目标 / 改周期")
    class Commands {

        private Project newProject() {
            return Project.create(ProjectId.newId(), name("原名"),
                    new ProjectGoal("原目标"), new ProjectPeriod("原周期"));
        }

        @Test
        @DisplayName("rename 产生 Renamed 事件，状态更新")
        void rename_emits_event_and_updates_state() {
            Project project = newProject();
            project.markEventsAsCommitted();

            project.rename(name("新名"));

            assertThat(project.name().value()).isEqualTo("新名");
            assertThat(project.version()).isEqualTo(2);
            assertThat(project.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOf(ProjectEvent.Renamed.class);
        }

        @Test
        @DisplayName("rename 相同名字是幂等的 —— 不产生新事件")
        void rename_same_name_is_noop() {
            Project project = newProject();
            project.markEventsAsCommitted();

            project.rename(name("原名"));

            assertThat(project.version()).isEqualTo(1);
            assertThat(project.getUncommittedEvents()).isEmpty();
        }

        @Test
        @DisplayName("changeGoal 支持清空（传 null）")
        void change_goal_to_null_emits_event() {
            Project project = newProject();
            project.markEventsAsCommitted();

            project.changeGoal(null);

            assertThat(project.goal()).isEmpty();
            assertThat(project.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOfSatisfying(ProjectEvent.GoalChanged.class,
                            e -> assertThat(e.newGoal()).isNull());
        }

        @Test
        @DisplayName("changePeriod 相同值是幂等的")
        void change_period_same_value_is_noop() {
            Project project = newProject();
            project.markEventsAsCommitted();

            project.changePeriod(new ProjectPeriod("原周期"));

            assertThat(project.getUncommittedEvents()).isEmpty();
        }

        @Test
        @DisplayName("delete 产生 Deleted 事件，再次 delete 幂等")
        void delete_is_idempotent() {
            Project project = newProject();
            project.markEventsAsCommitted();

            project.delete();
            assertThat(project.isDeleted()).isTrue();
            assertThat(project.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOf(ProjectEvent.Deleted.class);

            project.markEventsAsCommitted();
            project.delete();
            assertThat(project.getUncommittedEvents()).isEmpty();
        }

        @Test
        @DisplayName("已删除的项目再 rename / changeGoal → ProjectDeletedException")
        void cannot_modify_after_delete() {
            Project project = newProject();
            project.delete();

            assertThatThrownBy(() -> project.rename(name("任意")))
                    .isInstanceOf(ProjectDeletedException.class);
            assertThatThrownBy(() -> project.changeGoal(new ProjectGoal("x")))
                    .isInstanceOf(ProjectDeletedException.class);
            assertThatThrownBy(() -> project.changePeriod(new ProjectPeriod("x")))
                    .isInstanceOf(ProjectDeletedException.class);
        }
    }

    @Nested
    @DisplayName("reconstitute —— 从事件流重建")
    class Reconstitute {

        @Test
        @DisplayName("按事件顺序还原到最新状态，不产生新未提交事件")
        void replays_history_without_new_events() {
            ProjectId id = ProjectId.newId();
            List<DomainEvent> history = List.of(
                    ProjectEvent.Created.now(id, name("初"), null, null),
                    ProjectEvent.Renamed.now(id, name("中")),
                    ProjectEvent.GoalChanged.now(id, new ProjectGoal("目标")),
                    ProjectEvent.PeriodChanged.now(id, new ProjectPeriod("4 周"))
            );

            Project project = Project.reconstitute(id, history);

            assertThat(project.id()).isEqualTo(id);
            assertThat(project.version()).isEqualTo(4);
            assertThat(project.name().value()).isEqualTo("中");
            assertThat(project.goal()).map(ProjectGoal::value).contains("目标");
            assertThat(project.period()).map(ProjectPeriod::value).contains("4 周");
            assertThat(project.getUncommittedEvents()).isEmpty();
        }

        @Test
        @DisplayName("重建后可继续执行命令，version 从重建后的基础上累加")
        void can_append_command_after_reconstitute() {
            ProjectId id = ProjectId.newId();
            List<DomainEvent> history = List.of(
                    ProjectEvent.Created.now(id, name("初"), null, null)
            );

            Project project = Project.reconstitute(id, history);
            project.rename(name("重建后改名"));

            assertThat(project.version()).isEqualTo(2);
            assertThat(project.getUncommittedEvents()).hasSize(1);
        }

        @Test
        @DisplayName("包含 Deleted 的历史会还原到 deleted 状态")
        void history_with_delete_restores_deleted_state() {
            ProjectId id = ProjectId.newId();
            List<DomainEvent> history = List.of(
                    ProjectEvent.Created.now(id, name("x"), null, null),
                    ProjectEvent.Deleted.now(id)
            );

            Project project = Project.reconstitute(id, history);

            assertThat(project.isDeleted()).isTrue();
            assertThatThrownBy(() -> project.rename(name("不允许")))
                    .isInstanceOf(ProjectDeletedException.class);
        }
    }
}
