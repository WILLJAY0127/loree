package com.loree.platform;

import java.util.Set;

final class InspectionDays {

    static final Set<String> ALLOWED = Set.of(
            "MONDAY",
            "TUESDAY",
            "WEDNESDAY",
            "THURSDAY",
            "FRIDAY",
            "SATURDAY",
            "SUNDAY");

    private InspectionDays() {
    }

    static void validate(String day) {
        if (day == null || day.isBlank()) {
            throw new IllegalArgumentException("inspectionDay 不可为空");
        }
        String u = day.trim().toUpperCase();
        if (!ALLOWED.contains(u)) {
            throw new IllegalArgumentException(
                    "inspectionDay 必须是 MONDAY … SUNDAY 之一，收到: " + day);
        }
    }
}
