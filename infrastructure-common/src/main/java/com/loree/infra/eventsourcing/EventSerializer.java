package com.loree.infra.eventsourcing;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.loree.shared.domain.DomainEvent;
import org.springframework.stereotype.Component;

/**
 * 领域事件 JSON 序列化器。
 *
 * <p>职责：
 * <ul>
 *   <li>{@link #serialize(DomainEvent)} —— 事件对象 → JSONB 字符串（存入 {@code event_store.payload}）</li>
 *   <li>{@link #deserialize(String, String)} —— 根据 {@code event_type} + JSON 字符串还原事件对象</li>
 * </ul>
 *
 * <p>本类不直接处理 Java 类名，一律通过 {@link EventTypeRegistry} 做逻辑名 ↔ 类的转换，
 * 保证未来重构事件类时历史数据不受影响。
 */
@Component
public class EventSerializer {

    private final ObjectMapper objectMapper;
    private final EventTypeRegistry registry;

    public EventSerializer(ObjectMapper objectMapper, EventTypeRegistry registry) {
        this.objectMapper = objectMapper;
        this.registry = registry;
    }

    /**
     * 序列化事件为 JSON 字符串。
     */
    public String serialize(DomainEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new EventSerializationException(
                    "事件 %s 序列化失败".formatted(event.getClass().getName()), e);
        }
    }

    /**
     * 按注册表名查找类并反序列化。
     *
     * @param eventTypeName {@code event_store.event_type} 列值，如 {@code "TaskApproved"}
     * @param payloadJson   {@code event_store.payload} 列 JSON 字符串
     */
    public DomainEvent deserialize(String eventTypeName, String payloadJson) {
        Class<? extends DomainEvent> eventClass = registry.classFor(eventTypeName);
        try {
            return objectMapper.readValue(payloadJson, eventClass);
        } catch (JsonProcessingException e) {
            throw new EventSerializationException(
                    "事件反序列化失败：type=%s, class=%s".formatted(eventTypeName, eventClass.getName()), e);
        }
    }

    /**
     * 查注册表名（委托给 registry，便于上层只注入 EventSerializer）。
     */
    public String nameOf(DomainEvent event) {
        return registry.nameOf(event.getClass());
    }
}
