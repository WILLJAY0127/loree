package com.loree.infra.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * 全局 {@link Clock} Bean。
 *
 * <p>领域 / 应用层通过注入 {@link Clock} 获取"当前时间"（而非直接调用
 * {@code Instant.now()}），使得集成测试可以通过 {@code @MockBean Clock} 或
 * {@link Clock#fixed} 精确控制时间相关的分支（如周度巡检的跨周边界）。
 *
 * <p>生产环境默认 {@link Clock#systemUTC()}：与后端所有 {@code Instant}
 * 使用 UTC 基准对齐，{@code InspectionWeek.currentWeekOf} 取到的"周一日期"
 * 与事件存储的 {@code occurred_at} 时区一致。
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
