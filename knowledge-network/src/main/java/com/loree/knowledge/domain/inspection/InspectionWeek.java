package com.loree.knowledge.domain.inspection;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

/**
 * 巡检"周"的定义与工具（纯领域工具，无 Spring 依赖）。
 *
 * <h3>定义</h3>
 * 一周以 ISO 周一为起点、周日为终点，时区取 {@code UTC}，以保证多时区部署下"本周"
 * 语义稳定（后端服务所有 {@code Instant} 均为 UTC）。{@code weekOf} 统一表示为该周周一
 * 的 {@link LocalDate}。
 *
 * <h3>常用方法</h3>
 * <ul>
 *   <li>{@link #weekOf(Instant)} —— 某时刻所在周的周一日期</li>
 *   <li>{@link #weekStart(LocalDate)} —— 周一 0 点的 {@link Instant}</li>
 *   <li>{@link #currentWeekOf(Clock)} —— 当前周一（参数化 Clock 便于测试）</li>
 * </ul>
 */
public final class InspectionWeek {

    public static final ZoneId ZONE = ZoneId.of("UTC");

    private InspectionWeek() {}

    public static LocalDate weekOf(Instant instant) {
        return instant.atZone(ZONE).toLocalDate()
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public static LocalDate currentWeekOf(Clock clock) {
        return weekOf(clock.instant());
    }

    public static Instant weekStart(LocalDate weekOf) {
        return ZonedDateTime.of(weekOf, java.time.LocalTime.MIDNIGHT, ZONE).toInstant();
    }
}
