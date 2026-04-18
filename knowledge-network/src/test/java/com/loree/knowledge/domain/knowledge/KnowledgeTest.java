package com.loree.knowledge.domain.knowledge;

import com.loree.shared.domain.DomainEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Knowledge 聚合根与值对象的纯单元测试。
 *
 * <p>不加载 Spring 上下文；验证：
 * <ul>
 *   <li>6 个值对象的不变量（ID / Content / Tag / TagSet / Priority / PriorityChangeSource）</li>
 *   <li>{@code deposit} 工厂方法的事件字段映射</li>
 *   <li>ACTIVE / ARCHIVED 双态之间的合法 / 非法转移</li>
 *   <li>同值 no-op：changeContent / changeTags / changePriority 新旧相等时不产生事件</li>
 *   <li>{@code reconstitute} 还原状态后命令仍可继续执行且版本号累加正确</li>
 * </ul>
 */
class KnowledgeTest {

    private static final UUID PROJECT_ID = UUID.randomUUID();

    private static KnowledgeContent content(String s) {
        return KnowledgeContent.of(s);
    }

    private static TagSet tags(String... names) {
        return TagSet.of(names);
    }

    private static Knowledge newActiveKnowledge() {
        return Knowledge.deposit(
                KnowledgeId.newId(),
                UUID.randomUUID(),
                PROJECT_ID,
                content("尾递归可通过累加器参数把线性栈变成常量空间"),
                tags("递归", "函数式"),
                Priority.P1
        );
    }

    // ================================================================= 值对象

    @Nested
    @DisplayName("值对象不变量")
    class ValueObjects {

        @Test
        @DisplayName("KnowledgeId.newId 每次不同")
        void knowledge_id_is_unique() {
            assertThat(KnowledgeId.newId()).isNotEqualTo(KnowledgeId.newId());
        }

        @Test
        @DisplayName("KnowledgeContent 拒绝 null / 空白 / 超长")
        void content_rejects_invalid() {
            assertThatThrownBy(() -> new KnowledgeContent(null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new KnowledgeContent("   \t\n "))
                    .isInstanceOf(IllegalArgumentException.class);
            String tooLong = "x".repeat(KnowledgeContent.MAX_LENGTH + 1);
            assertThatThrownBy(() -> new KnowledgeContent(tooLong))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("KnowledgeContent trim 首尾空白")
        void content_trims() {
            assertThat(content("  hello  ").value()).isEqualTo("hello");
        }

        @Test
        @DisplayName("KnowledgeContent.preview 正常截断或原样返回")
        void content_preview() {
            assertThat(content("abcdefg").preview(3)).isEqualTo("abc");
            assertThat(content("abc").preview(10)).isEqualTo("abc");
            assertThatThrownBy(() -> content("abc").preview(0))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("Tag 拒绝空白 / 超长 / 换行制表符")
        void tag_rejects_invalid() {
            assertThatThrownBy(() -> new Tag(null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new Tag("   "))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new Tag("x".repeat(Tag.MAX_LENGTH + 1)))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new Tag("含\n换行"))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new Tag("含\tTab"))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("Tag 大小写敏感")
        void tag_case_sensitive() {
            assertThat(Tag.of("递归")).isNotEqualTo(Tag.of("Recursion"));
            assertThat(Tag.of("foo")).isNotEqualTo(Tag.of("Foo"));
        }

        @Test
        @DisplayName("TagSet 拒绝空 / null 元素 / 超出 [1,3]")
        void tagset_rejects_invalid_size() {
            assertThatThrownBy(() -> new TagSet(null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(TagSet::of)
                    .isInstanceOf(IllegalArgumentException.class);
            List<Tag> four = List.of(Tag.of("a"), Tag.of("b"), Tag.of("c"), Tag.of("d"));
            assertThatThrownBy(() -> new TagSet(four))
                    .isInstanceOf(IllegalArgumentException.class);
            List<Tag> withNull = new ArrayList<>();
            withNull.add(Tag.of("x"));
            withNull.add(null);
            assertThatThrownBy(() -> new TagSet(withNull))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("TagSet 去重保留首次出现顺序")
        void tagset_dedups_preserving_order() {
            TagSet t = TagSet.of("A", "B", "A");
            assertThat(t.size()).isEqualTo(2);
            assertThat(t.tags()).extracting(Tag::name).containsExactly("A", "B");
        }

        @Test
        @DisplayName("TagSet 返回不可变视图")
        void tagset_is_immutable() {
            TagSet t = tags("a", "b");
            assertThatThrownBy(() -> t.tags().add(Tag.of("c")))
                    .isInstanceOf(UnsupportedOperationException.class);
        }

        @Test
        @DisplayName("Priority.of 支持大小写 + 未知值抛异常")
        void priority_of_parses() {
            assertThat(Priority.of("P1")).isEqualTo(Priority.P1);
            assertThat(Priority.of(" p2 ")).isEqualTo(Priority.P2);
            assertThat(Priority.of("p3")).isEqualTo(Priority.P3);
            assertThatThrownBy(() -> Priority.of(null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> Priority.of("P4"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    // ================================================================= deposit

    @Nested
    @DisplayName("deposit 工厂")
    class Deposit {

        @Test
        @DisplayName("deposit 生成 ACTIVE 知识点并产出 Deposited 事件")
        void deposit_emits_event() {
            KnowledgeId id = KnowledgeId.newId();
            UUID taskId = UUID.randomUUID();
            Knowledge k = Knowledge.deposit(
                    id, taskId, PROJECT_ID,
                    content("一点知识"),
                    tags("T1", "T2"),
                    Priority.P2);

            assertThat(k.id()).isEqualTo(id);
            assertThat(k.version()).isEqualTo(1);
            assertThat(k.taskId()).isEqualTo(taskId);
            assertThat(k.projectId()).isEqualTo(PROJECT_ID);
            assertThat(k.priority()).isEqualTo(Priority.P2);
            assertThat(k.isArchived()).isFalse();
            assertThat(k.tags().size()).isEqualTo(2);

            List<DomainEvent> events = k.getUncommittedEvents();
            assertThat(events).hasSize(1);
            assertThat(events.get(0)).isInstanceOfSatisfying(KnowledgeEvent.Deposited.class, e -> {
                assertThat(e.knowledgeId()).isEqualTo(id);
                assertThat(e.taskId()).isEqualTo(taskId);
                assertThat(e.projectId()).isEqualTo(PROJECT_ID);
                assertThat(e.priority()).isEqualTo(Priority.P2);
                assertThat(e.content().value()).isEqualTo("一点知识");
            });
        }

        @Test
        @DisplayName("deposit 允许 taskId 为 null（独立创建）")
        void deposit_allows_null_task_id() {
            Knowledge k = Knowledge.deposit(
                    KnowledgeId.newId(), null, PROJECT_ID,
                    content("独立创建"), tags("X"), Priority.P3);
            assertThat(k.taskId()).isNull();
            assertThat(k.getUncommittedEvents().get(0))
                    .isInstanceOfSatisfying(KnowledgeEvent.Deposited.class,
                            e -> assertThat(e.taskId()).isNull());
        }

        @Test
        @DisplayName("deposit 拒绝 null 必填参数")
        void deposit_rejects_nulls() {
            KnowledgeId id = KnowledgeId.newId();
            assertThatThrownBy(() -> Knowledge.deposit(null, null, PROJECT_ID, content("c"), tags("a"), Priority.P1))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> Knowledge.deposit(id, null, null, content("c"), tags("a"), Priority.P1))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> Knowledge.deposit(id, null, PROJECT_ID, null, tags("a"), Priority.P1))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> Knowledge.deposit(id, null, PROJECT_ID, content("c"), null, Priority.P1))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> Knowledge.deposit(id, null, PROJECT_ID, content("c"), tags("a"), null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    // ================================================================= edit (ACTIVE)

    @Nested
    @DisplayName("ACTIVE 态编辑命令")
    class EditActive {

        @Test
        @DisplayName("changeContent 产出 ContentUpdated 事件")
        void change_content() {
            Knowledge k = newActiveKnowledge();
            k.markEventsAsCommitted();

            KnowledgeContent newValue = content("新的内容");
            k.changeContent(newValue);

            assertThat(k.content()).isEqualTo(newValue);
            assertThat(k.version()).isEqualTo(2);
            assertThat(k.getUncommittedEvents()).singleElement()
                    .isInstanceOf(KnowledgeEvent.ContentUpdated.class);
        }

        @Test
        @DisplayName("changeContent 内容未变化 no-op")
        void change_content_noop() {
            Knowledge k = newActiveKnowledge();
            KnowledgeContent same = k.content();
            k.markEventsAsCommitted();

            k.changeContent(same);

            assertThat(k.version()).isEqualTo(1);
            assertThat(k.getUncommittedEvents()).isEmpty();
        }

        @Test
        @DisplayName("changeTags 产出 TagsUpdated 事件")
        void change_tags() {
            Knowledge k = newActiveKnowledge();
            k.markEventsAsCommitted();

            TagSet next = tags("新标签A", "新标签B", "新标签C");
            k.changeTags(next);

            assertThat(k.tags()).isEqualTo(next);
            assertThat(k.getUncommittedEvents()).singleElement()
                    .isInstanceOf(KnowledgeEvent.TagsUpdated.class);
        }

        @Test
        @DisplayName("changeTags 标签相等 no-op")
        void change_tags_noop() {
            Knowledge k = newActiveKnowledge();
            TagSet same = TagSet.of("递归", "函数式");
            k.markEventsAsCommitted();

            k.changeTags(same);

            assertThat(k.getUncommittedEvents()).isEmpty();
        }

        @Test
        @DisplayName("changePriority MANUAL 写入 oldPriority / newPriority / source")
        void change_priority_manual() {
            Knowledge k = newActiveKnowledge();
            k.markEventsAsCommitted();

            k.changePriority(Priority.P3, PriorityChangeSource.MANUAL);

            assertThat(k.priority()).isEqualTo(Priority.P3);
            assertThat(k.getUncommittedEvents()).singleElement()
                    .isInstanceOfSatisfying(KnowledgeEvent.PriorityChanged.class, e -> {
                        assertThat(e.oldPriority()).isEqualTo(Priority.P1);
                        assertThat(e.newPriority()).isEqualTo(Priority.P3);
                        assertThat(e.source()).isEqualTo(PriorityChangeSource.MANUAL);
                    });
        }

        @Test
        @DisplayName("changePriority AUTO 正常发事件（用于 M3 回写）")
        void change_priority_auto() {
            Knowledge k = newActiveKnowledge();
            k.markEventsAsCommitted();

            k.changePriority(Priority.P2, PriorityChangeSource.AUTO);

            assertThat(k.getUncommittedEvents()).singleElement()
                    .isInstanceOfSatisfying(KnowledgeEvent.PriorityChanged.class, e ->
                            assertThat(e.source()).isEqualTo(PriorityChangeSource.AUTO));
        }

        @Test
        @DisplayName("changePriority 同值 no-op")
        void change_priority_noop() {
            Knowledge k = newActiveKnowledge();
            k.markEventsAsCommitted();

            k.changePriority(Priority.P1, PriorityChangeSource.MANUAL);

            assertThat(k.getUncommittedEvents()).isEmpty();
        }
    }

    // ================================================================= archive / restore

    @Nested
    @DisplayName("归档状态机")
    class ArchiveRestore {

        @Test
        @DisplayName("archive 从 ACTIVE → ARCHIVED")
        void archive_active() {
            Knowledge k = newActiveKnowledge();
            k.markEventsAsCommitted();

            k.archive();

            assertThat(k.isArchived()).isTrue();
            assertThat(k.archivedAt()).isNotNull();
            assertThat(k.getUncommittedEvents()).singleElement()
                    .isInstanceOf(KnowledgeEvent.Archived.class);
        }

        @Test
        @DisplayName("ARCHIVED 态再 archive 抛 KnowledgeStateException")
        void archive_archived_fails() {
            Knowledge k = newActiveKnowledge();
            k.archive();

            assertThatThrownBy(k::archive)
                    .isInstanceOf(KnowledgeStateException.class)
                    .satisfies(ex -> {
                        KnowledgeStateException kse = (KnowledgeStateException) ex;
                        assertThat(kse.currentlyArchived()).isTrue();
                        assertThat(kse.attemptedAction()).isEqualTo("archive");
                    });
        }

        @Test
        @DisplayName("ARCHIVED 态编辑一律抛 KnowledgeStateException")
        void edit_archived_fails() {
            Knowledge k = newActiveKnowledge();
            k.archive();

            assertThatThrownBy(() -> k.changeContent(content("新")))
                    .isInstanceOf(KnowledgeStateException.class);
            assertThatThrownBy(() -> k.changeTags(tags("a")))
                    .isInstanceOf(KnowledgeStateException.class);
            assertThatThrownBy(() -> k.changePriority(Priority.P2, PriorityChangeSource.MANUAL))
                    .isInstanceOf(KnowledgeStateException.class);
        }

        @Test
        @DisplayName("ACTIVE 态 restore 抛 KnowledgeStateException（currentlyArchived=false）")
        void restore_active_fails() {
            Knowledge k = newActiveKnowledge();

            assertThatThrownBy(k::restore)
                    .isInstanceOf(KnowledgeStateException.class)
                    .satisfies(ex -> {
                        KnowledgeStateException kse = (KnowledgeStateException) ex;
                        assertThat(kse.currentlyArchived()).isFalse();
                        assertThat(kse.attemptedAction()).isEqualTo("restore");
                    });
        }

        @Test
        @DisplayName("restore 后 archivedAt 清空并可再次编辑")
        void restore_resumes_edit() {
            Knowledge k = newActiveKnowledge();
            k.archive();
            k.restore();

            assertThat(k.isArchived()).isFalse();
            assertThat(k.archivedAt()).isNull();

            k.changeContent(content("恢复后编辑"));
            assertThat(k.content().value()).isEqualTo("恢复后编辑");
        }
    }

    // ================================================================= reconstitute

    @Nested
    @DisplayName("reconstitute 事件重放")
    class Reconstitute {

        @Test
        @DisplayName("从完整事件流重建聚合状态")
        void reconstitute_full_stream() {
            Knowledge original = newActiveKnowledge();
            original.changeContent(content("改1"));
            original.changeTags(tags("A", "B"));
            original.changePriority(Priority.P3, PriorityChangeSource.MANUAL);
            original.archive();
            List<DomainEvent> history = new ArrayList<>(original.getUncommittedEvents());
            assertThat(history).hasSize(5);

            Knowledge reloaded = Knowledge.reconstitute(original.id(), history);

            assertThat(reloaded.version()).isEqualTo(5);
            assertThat(reloaded.content().value()).isEqualTo("改1");
            assertThat(reloaded.tags()).isEqualTo(tags("A", "B"));
            assertThat(reloaded.priority()).isEqualTo(Priority.P3);
            assertThat(reloaded.isArchived()).isTrue();
            assertThat(reloaded.getUncommittedEvents()).isEmpty();
        }

        @Test
        @DisplayName("重建后仍可继续命令且版本号累加")
        void reconstitute_then_command() {
            Knowledge original = newActiveKnowledge();
            List<DomainEvent> history = new ArrayList<>(original.getUncommittedEvents());

            Knowledge reloaded = Knowledge.reconstitute(original.id(), history);
            reloaded.archive();

            assertThat(reloaded.version()).isEqualTo(2);
            assertThat(reloaded.isArchived()).isTrue();
            assertThat(reloaded.getUncommittedEvents()).singleElement()
                    .isInstanceOf(KnowledgeEvent.Archived.class);
        }
    }
}
