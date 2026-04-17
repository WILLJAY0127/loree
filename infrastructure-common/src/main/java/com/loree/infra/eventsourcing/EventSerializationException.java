package com.loree.infra.eventsourcing;

import com.loree.shared.domain.DomainException;

/**
 * 事件序列化 / 反序列化失败。
 *
 * <p>通常由 Jackson 类型不匹配、JSON 格式错误或注册表缺失引起。
 * 属于不可恢复的基础设施错误，上层不应 catch 后继续写入。
 */
public final class EventSerializationException extends DomainException {

    public EventSerializationException(String message, Throwable cause) {
        super(message, cause);
    }
}
