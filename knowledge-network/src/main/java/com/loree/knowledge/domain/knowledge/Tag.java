package com.loree.knowledge.domain.knowledge;

import com.loree.shared.domain.ValueObject;

/**
 * 单个标签值对象。
 *
 * <h3>不变量</h3>
 * <ul>
 *   <li>非 null、去首尾空白后非空</li>
 *   <li>字符长度 &le; {@value #MAX_LENGTH}（与数据库 {@code tag_view.tag_name}
 *       VARCHAR(100) 对齐）</li>
 *   <li>不允许内部换行 / 制表符（避免标签失控换行影响下拉展示）</li>
 * </ul>
 *
 * <p>大小写敏感：{@code "递归" ≠ "Recursion"}，但 {@code "递归" == "递归"}。
 * 系统不做大小写归一化，由 {@code tag_view} 投影层决定是否按前端习惯再归一。
 */
public record Tag(String name) implements ValueObject {

    public static final int MAX_LENGTH = 100;

    public Tag {
        if (name == null) {
            throw new IllegalArgumentException("Tag.name 不可为 null");
        }
        name = name.trim();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Tag.name 不可为空白");
        }
        if (name.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "Tag.name 长度不可超过 %d（当前 %d）".formatted(MAX_LENGTH, name.length()));
        }
        if (name.indexOf('\n') >= 0 || name.indexOf('\r') >= 0 || name.indexOf('\t') >= 0) {
            throw new IllegalArgumentException("Tag.name 不可包含换行或制表符：%s".formatted(name));
        }
    }

    public static Tag of(String raw) {
        return new Tag(raw);
    }

    @Override
    public String toString() {
        return name;
    }
}
