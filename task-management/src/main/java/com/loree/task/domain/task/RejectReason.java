package com.loree.task.domain.task;

import com.loree.shared.domain.ValueObject;

/**
 * 驳回原因值对象。
 *
 * <h3>不变量</h3>
 * <ul>
 *   <li>非 null、去首尾空白后非空</li>
 *   <li>字符长度 &le; {@value #MAX_LENGTH}</li>
 * </ul>
 *
 * <p>进入 {@code REJECTED} 状态时必须附带原因（产品规范），避免"静默驳回"
 * 导致复盘时无从追溯。restart 不清空本字段，保留作为历史痕迹。
 */
public record RejectReason(String value) implements ValueObject {

    public static final int MAX_LENGTH = 500;

    public RejectReason {
        if (value == null) {
            throw new IllegalArgumentException("驳回原因不可为 null");
        }
        value = value.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("驳回原因不可为空白");
        }
        if (value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "驳回原因长度不可超过 %d（当前 %d）".formatted(MAX_LENGTH, value.length()));
        }
    }

    public static RejectReason of(String raw) {
        return new RejectReason(raw);
    }

    @Override
    public String toString() {
        return value;
    }
}
