package com.loree.infra.eventsourcing;

import com.loree.shared.domain.DomainEvent;
import com.loree.shared.domain.EventType;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 领域事件类型注册表。
 *
 * <p>启动时扫描基础包下所有 {@link EventType} 注解的类，建立双向映射：
 * <ul>
 *   <li>{@code String name → Class<? extends DomainEvent>} 用于反序列化</li>
 *   <li>{@code Class<? extends DomainEvent> → String name} 用于序列化</li>
 * </ul>
 *
 * <p><b>扫描基础包</b>：默认 {@code com.loree}，覆盖所有 BC 模块的事件类。
 *
 * <h3>为什么不用手动 register(Class) 调用？</h3>
 * <p>自动扫描方式一次性发现所有事件类，避免在每个 BC 写 "注册代码"，
 * 并保证运行时立刻暴露类名冲突（两个类用了同一个 {@code @EventType("...")} 时启动即失败）。
 */
@Component
public class EventTypeRegistry {

    private static final String DEFAULT_BASE_PACKAGE = "com.loree";

    private final Map<String, Class<? extends DomainEvent>> nameToClass;
    private final Map<Class<? extends DomainEvent>, String> classToName;

    public EventTypeRegistry() {
        this(DEFAULT_BASE_PACKAGE);
    }

    public EventTypeRegistry(String basePackage) {
        Map<String, Class<? extends DomainEvent>> n2c = new HashMap<>();
        Map<Class<? extends DomainEvent>, String> c2n = new HashMap<>();
        scanAndRegister(basePackage, n2c, c2n);
        this.nameToClass = Collections.unmodifiableMap(n2c);
        this.classToName = Collections.unmodifiableMap(c2n);
    }

    private void scanAndRegister(String basePackage,
                                  Map<String, Class<? extends DomainEvent>> n2c,
                                  Map<Class<? extends DomainEvent>, String> c2n) {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false) {
                    @Override
                    protected boolean isCandidateComponent(
                            org.springframework.beans.factory.annotation.AnnotatedBeanDefinition beanDefinition) {
                        // 默认实现会过滤掉非独立顶级类，这里放宽以包含 nested record
                        return beanDefinition.getMetadata().isIndependent()
                                || beanDefinition.getMetadata().hasEnclosingClass();
                    }
                };
        scanner.addIncludeFilter(new AnnotationTypeFilter(EventType.class));

        Set<BeanDefinition> candidates = scanner.findCandidateComponents(basePackage);
        for (BeanDefinition bd : candidates) {
            Class<?> clazz = resolveClass(bd.getBeanClassName());
            if (!DomainEvent.class.isAssignableFrom(clazz)) {
                throw new IllegalStateException(
                        "类 %s 标注了 @EventType 但未实现 DomainEvent 接口".formatted(clazz.getName()));
            }
            EventType ann = clazz.getAnnotation(EventType.class);
            String name = ann.value();
            @SuppressWarnings("unchecked")
            Class<? extends DomainEvent> eventClass = (Class<? extends DomainEvent>) clazz;

            Class<?> previous = n2c.putIfAbsent(name, eventClass);
            if (previous != null && previous != eventClass) {
                throw new IllegalStateException(
                        "@EventType(\"%s\") 名称冲突：%s 与 %s".formatted(
                                name, previous.getName(), eventClass.getName()));
            }
            c2n.put(eventClass, name);
        }
    }

    private Class<?> resolveClass(String className) {
        try {
            return ClassUtils.forName(className, getClass().getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("无法加载事件类：" + className, e);
        }
    }

    /**
     * 根据 Java 类查注册表名，用于序列化时写 {@code event_type} 列。
     */
    public String nameOf(Class<? extends DomainEvent> eventClass) {
        String name = classToName.get(eventClass);
        if (name == null) {
            throw new IllegalStateException(
                    "事件类 %s 未被 EventTypeRegistry 识别，请在类上添加 @EventType 注解".formatted(
                            eventClass.getName()));
        }
        return name;
    }

    /**
     * 根据注册表名查 Java 类，用于从 DB 读取事件后反序列化。
     */
    public Class<? extends DomainEvent> classFor(String name) {
        Class<? extends DomainEvent> clazz = nameToClass.get(name);
        if (clazz == null) {
            throw new IllegalStateException(
                    "未知事件类型 \"%s\"，请检查是否遗漏了 @EventType 注解或注册表未刷新".formatted(name));
        }
        return clazz;
    }

    /**
     * 查询是否包含某注册名，用于幂等判断。
     */
    public Optional<Class<? extends DomainEvent>> find(String name) {
        return Optional.ofNullable(nameToClass.get(name));
    }

    /**
     * 已注册的事件数量，用于启动日志 / 诊断。
     */
    public int size() {
        return nameToClass.size();
    }

    /**
     * 只读视图（便于单元测试和诊断）。
     */
    public Map<String, Class<? extends DomainEvent>> registrations() {
        return nameToClass;
    }
}
