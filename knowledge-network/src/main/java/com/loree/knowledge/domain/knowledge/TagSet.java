package com.loree.knowledge.domain.knowledge;

import com.loree.shared.domain.ValueObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 标签集合值对象（对应 PRD K11 的"1～3 个标签"硬约束）。
 *
 * <h3>不变量</h3>
 * <ul>
 *   <li>标签数量 {@value #MIN_SIZE} ≤ size ≤ {@value #MAX_SIZE}</li>
 *   <li>不允许重复（按 {@link Tag#name()} 相等判定）；构造器会保留首次出现顺序去重</li>
 *   <li>只读快照：构造后返回的 {@link #tags()} 是不可变列表</li>
 * </ul>
 *
 * <p>顺序敏感保留：用户输入 {@code ["A", "B", "C"]} 与 {@code ["C", "B", "A"]}
 * 是两个不同的 TagSet（顺序有业务意义 —— 前端按输入顺序展示）。
 */
public record TagSet(List<Tag> tags) implements ValueObject {

    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = 3;

    public TagSet {
        if (tags == null) {
            throw new IllegalArgumentException("TagSet.tags 不可为 null");
        }
        LinkedHashSet<Tag> deduped = new LinkedHashSet<>();
        for (Tag t : tags) {
            if (t == null) {
                throw new IllegalArgumentException("TagSet 中不允许 null 标签");
            }
            deduped.add(t);
        }
        if (deduped.size() < MIN_SIZE || deduped.size() > MAX_SIZE) {
            throw new IllegalArgumentException(
                    "TagSet 大小必须在 [%d, %d]（当前去重后 %d）"
                            .formatted(MIN_SIZE, MAX_SIZE, deduped.size()));
        }
        tags = Collections.unmodifiableList(new ArrayList<>(deduped));
    }

    /**
     * 从字符串集合构造（自动包 Tag + 去空白 + 去重，保留首次出现顺序）。
     */
    public static TagSet of(Collection<String> rawNames) {
        if (rawNames == null) {
            throw new IllegalArgumentException("rawNames 不可为 null");
        }
        List<Tag> wrapped = new ArrayList<>(rawNames.size());
        for (String raw : rawNames) {
            wrapped.add(Tag.of(raw));
        }
        return new TagSet(wrapped);
    }

    public static TagSet of(String... rawNames) {
        return of(List.of(rawNames));
    }

    public boolean contains(Tag tag) {
        return tags.contains(tag);
    }

    public int size() {
        return tags.size();
    }

    @Override
    public String toString() {
        return tags.toString();
    }
}
