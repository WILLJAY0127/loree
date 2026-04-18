package com.loree.task.domain.task;

import com.loree.shared.domain.ValueObject;

/**
 * 任务标题值对象。
 *
 * <h3>不变量</h3>
 * <ul>
 *   <li>非 null、去首尾空白后非空</li>
 *   <li>字符长度 &le; {@value #MAX_LENGTH}（与 API 契约 / 数据库 VARCHAR(500) 对齐）</li>
 * </ul>
 *
 * <p>产品文案建议"动作 + 内容"结构（例："完成 CS61A 第二章练习"），但当前版本
 * 采用宽松校验：只保证非空与长度上限。格式层面的规范依赖前端引导而非强校验，
 * 避免误伤合法但非标准写法的标题。未来如需升级为强校验，可在不破坏事件 schema
 * 的前提下仅收紧本构造器。
 */
public record TaskTitle(String value) implements ValueObject {

    public static final int MAX_LENGTH = 500;

    public TaskTitle {
        if (value == null) {
            throw new IllegalArgumentException("任务标题不可为 null");
        }
        value = value.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("任务标题不可为空白");
        }
        if (value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "任务标题长度不可超过 %d（当前 %d）".formatted(MAX_LENGTH, value.length()));
        }
    }

    public static TaskTitle of(String raw) {
        return new TaskTitle(raw);
    }

    @Override
    public String toString() {
        return value;
    }
}
