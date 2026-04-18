package com.loree.review.domain.schedule;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * PRD 复习间隔表（R3 / R8）——硬编码，不可配置。
 *
 * <p>第 1 轮「首次出现」由入库日 +1 天单独处理；本类只负责「完成一次复习后」
 * 到下一次复习的间隔天数。
 */
public final class SchedulingEngine {

    private SchedulingEngine() {
    }

    public static LocalDate firstDueDateUtc(Instant depositedAt) {
        LocalDate deposit = LocalDate.ofInstant(depositedAt, ZoneOffset.UTC);
        return deposit.plusDays(1);
    }

    /**
     * @param tierRoundBefore 当前档位下已完成「会」的次数（未完成首轮前为 0）
     */
    public static int gapDaysAfterYesReview(ReviewPriority priority, int tierRoundBefore) {
        int idx = Math.min(Math.max(tierRoundBefore, 0), 2);
        return switch (priority) {
            case P1 -> switch (idx) {
                case 0 -> 3;
                case 1 -> 7;
                default -> 7;
            };
            case P2 -> switch (idx) {
                case 0 -> 7;
                case 1 -> 14;
                default -> 14;
            };
            case P3 -> switch (idx) {
                case 0 -> 14;
                case 1 -> 30;
                default -> 30;
            };
        };
    }
}
