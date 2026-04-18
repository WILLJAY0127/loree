package com.loree.knowledge.domain.link;

import com.loree.knowledge.domain.knowledge.KnowledgeId;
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
 * KnowledgeLink 聚合根与值对象的纯单元测试。
 *
 * <p>覆盖：
 * <ul>
 *   <li>{@link KnowledgeLinkId} 基本语义</li>
 *   <li>无向规范化：传入任意 (a, b) 顺序都归一为 fromId &lt; toId</li>
 *   <li>自环拒绝：a == b 抛 {@link IllegalArgumentException}</li>
 *   <li>create 产出 {@link KnowledgeLinkEvent.Created}，版本 +1</li>
 *   <li>remove 产出 {@link KnowledgeLinkEvent.Removed}；REMOVED 是终态</li>
 *   <li>involves 查询能识别 from/to 两端</li>
 *   <li>reconstitute 重放事件后状态、版本正确</li>
 * </ul>
 */
class KnowledgeLinkTest {

    private static KnowledgeId smallerThan(KnowledgeId other) {
        while (true) {
            KnowledgeId candidate = KnowledgeId.newId();
            if (candidate.value().compareTo(other.value()) < 0) {
                return candidate;
            }
        }
    }

    @Nested
    @DisplayName("KnowledgeLinkId")
    class IdVO {

        @Test
        @DisplayName("newId 每次不同")
        void id_is_unique() {
            assertThat(KnowledgeLinkId.newId()).isNotEqualTo(KnowledgeLinkId.newId());
        }

        @Test
        @DisplayName("of 从 UUID / String 构造")
        void id_from_uuid_and_string() {
            UUID u = UUID.randomUUID();
            assertThat(KnowledgeLinkId.of(u).value()).isEqualTo(u);
            assertThat(KnowledgeLinkId.of(u.toString()).value()).isEqualTo(u);
        }

        @Test
        @DisplayName("null value 拒绝")
        void id_rejects_null() {
            assertThatThrownBy(() -> new KnowledgeLinkId(null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("create 工厂")
    class Create {

        @Test
        @DisplayName("传入 (small, big) 按顺序存储")
        void create_preserves_order_when_small_first() {
            KnowledgeId big = KnowledgeId.newId();
            KnowledgeId small = smallerThan(big);

            KnowledgeLink link = KnowledgeLink.create(KnowledgeLinkId.newId(), small, big);

            assertThat(link.fromId()).isEqualTo(small);
            assertThat(link.toId()).isEqualTo(big);
        }

        @Test
        @DisplayName("传入 (big, small) 自动交换为 (small, big)")
        void create_swaps_when_reversed() {
            KnowledgeId big = KnowledgeId.newId();
            KnowledgeId small = smallerThan(big);

            KnowledgeLink link = KnowledgeLink.create(KnowledgeLinkId.newId(), big, small);

            assertThat(link.fromId()).isEqualTo(small);
            assertThat(link.toId()).isEqualTo(big);
        }

        @Test
        @DisplayName("a == b 抛 IllegalArgumentException（禁止自环）")
        void create_rejects_self_link() {
            KnowledgeId same = KnowledgeId.newId();
            assertThatThrownBy(() -> KnowledgeLink.create(KnowledgeLinkId.newId(), same, same))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("自环");
        }

        @Test
        @DisplayName("null 参数拒绝")
        void create_rejects_nulls() {
            KnowledgeId any = KnowledgeId.newId();
            assertThatThrownBy(() -> KnowledgeLink.create(null, any, KnowledgeId.newId()))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> KnowledgeLink.create(KnowledgeLinkId.newId(), null, any))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> KnowledgeLink.create(KnowledgeLinkId.newId(), any, null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("create 产生 1 条 Created 事件，版本号 = 1")
        void create_emits_event() {
            KnowledgeLinkId id = KnowledgeLinkId.newId();
            KnowledgeId big = KnowledgeId.newId();
            KnowledgeId small = smallerThan(big);

            KnowledgeLink link = KnowledgeLink.create(id, small, big);

            assertThat(link.version()).isEqualTo(1);
            assertThat(link.isRemoved()).isFalse();
            assertThat(link.getUncommittedEvents()).singleElement()
                    .isInstanceOfSatisfying(KnowledgeLinkEvent.Created.class, e -> {
                        assertThat(e.linkId()).isEqualTo(id);
                        assertThat(e.fromId()).isEqualTo(small);
                        assertThat(e.toId()).isEqualTo(big);
                    });
        }
    }

    @Nested
    @DisplayName("remove 状态机")
    class Remove {

        private KnowledgeLink newLink() {
            KnowledgeId big = KnowledgeId.newId();
            KnowledgeId small = smallerThan(big);
            return KnowledgeLink.create(KnowledgeLinkId.newId(), small, big);
        }

        @Test
        @DisplayName("remove 从 ACTIVE → REMOVED")
        void remove_active() {
            KnowledgeLink link = newLink();
            link.markEventsAsCommitted();

            link.remove();

            assertThat(link.isRemoved()).isTrue();
            assertThat(link.removedAt()).isNotNull();
            assertThat(link.getUncommittedEvents()).singleElement()
                    .isInstanceOfSatisfying(KnowledgeLinkEvent.Removed.class, e -> {
                        assertThat(e.fromId()).isEqualTo(link.fromId());
                        assertThat(e.toId()).isEqualTo(link.toId());
                    });
        }

        @Test
        @DisplayName("REMOVED 态再 remove 抛 KnowledgeLinkAlreadyRemovedException")
        void remove_twice_fails() {
            KnowledgeLink link = newLink();
            link.remove();

            assertThatThrownBy(link::remove)
                    .isInstanceOf(KnowledgeLinkAlreadyRemovedException.class)
                    .satisfies(ex -> {
                        KnowledgeLinkAlreadyRemovedException k =
                                (KnowledgeLinkAlreadyRemovedException) ex;
                        assertThat(k.linkId()).isEqualTo(link.id());
                    });
        }
    }

    @Nested
    @DisplayName("查询工具")
    class Queries {

        @Test
        @DisplayName("involves 两端 KnowledgeId 都返回 true")
        void involves_both_ends() {
            KnowledgeId big = KnowledgeId.newId();
            KnowledgeId small = smallerThan(big);
            KnowledgeLink link = KnowledgeLink.create(KnowledgeLinkId.newId(), big, small);

            assertThat(link.involves(small)).isTrue();
            assertThat(link.involves(big)).isTrue();
            assertThat(link.involves(KnowledgeId.newId())).isFalse();
        }
    }

    @Nested
    @DisplayName("reconstitute 事件重放")
    class Reconstitute {

        @Test
        @DisplayName("Created + Removed 重放后版本 = 2 且 REMOVED")
        void reconstitute_full_stream() {
            KnowledgeId big = KnowledgeId.newId();
            KnowledgeId small = smallerThan(big);
            KnowledgeLink original = KnowledgeLink.create(KnowledgeLinkId.newId(), small, big);
            original.remove();
            List<DomainEvent> history = new ArrayList<>(original.getUncommittedEvents());

            KnowledgeLink reloaded = KnowledgeLink.reconstitute(original.id(), history);

            assertThat(reloaded.version()).isEqualTo(2);
            assertThat(reloaded.fromId()).isEqualTo(small);
            assertThat(reloaded.toId()).isEqualTo(big);
            assertThat(reloaded.isRemoved()).isTrue();
            assertThat(reloaded.getUncommittedEvents()).isEmpty();
        }

        @Test
        @DisplayName("仅 Created 重放后仍 ACTIVE，可继续 remove")
        void reconstitute_then_remove() {
            KnowledgeId big = KnowledgeId.newId();
            KnowledgeId small = smallerThan(big);
            KnowledgeLink original = KnowledgeLink.create(KnowledgeLinkId.newId(), small, big);
            List<DomainEvent> history = new ArrayList<>(original.getUncommittedEvents());

            KnowledgeLink reloaded = KnowledgeLink.reconstitute(original.id(), history);
            reloaded.remove();

            assertThat(reloaded.version()).isEqualTo(2);
            assertThat(reloaded.isRemoved()).isTrue();
        }
    }
}
