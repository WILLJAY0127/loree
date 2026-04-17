package com.loree.infra.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Jackson 全局配置。
 *
 * <p>要点：
 * <ul>
 *   <li>启用 {@code JavaTimeModule}：{@link java.time.Instant} 等类型序列化为 ISO-8601 字符串，不是时间戳数字</li>
 *   <li>关闭 {@code WRITE_DATES_AS_TIMESTAMPS}：强制 ISO-8601 文本</li>
 *   <li>忽略反序列化时 JSON 中出现的未知字段（事件 schema 演进兼容性）</li>
 *   <li>序列化时忽略 null 字段，保持 payload 紧凑</li>
 * </ul>
 */
@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonCustomizer() {
        return builder -> builder
                .modulesToInstall(new JavaTimeModule())
                .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .featuresToDisable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .serializationInclusion(JsonInclude.Include.NON_NULL);
    }

    /**
     * 直接暴露一个 {@link ObjectMapper} 供 {@code EventSerializer} 注入。
     * Spring Boot 已默认提供一个 ObjectMapper，此处不重复定义；
     * 若下游需要特殊定制，应显式构造私有副本而非覆盖全局。
     */
}
