package com.loree.task.domain.project;

import com.loree.shared.domain.ValueObject;

/**
 * 项目名称值对象。
 *
 * <h3>不变量</h3>
 * <ul>
 *   <li>非 null、去首尾空白后非空</li>
 *   <li>字符长度 &le; {@value #MAX_LENGTH}（与 API 契约 / 数据库 VARCHAR(200) 对齐）</li>
 * </ul>
 *
 * <p>构造时执行 trim，后续所有使用方看到的都是已规整化后的值。
 */
public record ProjectName(String value) implements ValueObject {

    public static final int MAX_LENGTH = 200;

    public ProjectName {
        if (value == null) {
            throw new IllegalArgumentException("项目名称不可为 null");
        }
        value = value.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("项目名称不可为空白");
        }
        if (value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "项目名称长度不可超过 %d（当前 %d）".formatted(MAX_LENGTH, value.length()));
        }
    }

    public static ProjectName of(String raw) {
        return new ProjectName(raw);
    }

    @Override
    public String toString() {
        return value;
    }
}
